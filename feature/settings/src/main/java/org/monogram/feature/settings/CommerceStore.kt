package org.monogram.feature.settings

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import kotlinx.coroutines.launch
import org.monogram.core.common.Outcome
import org.monogram.core.models.BotWebView
import org.monogram.core.models.CommerceRow
import org.monogram.core.models.PaymentForm
import org.monogram.core.models.PaymentResult
import org.monogram.core.models.StarsStatus
import org.monogram.core.models.ValidatedPaymentInfo
import org.monogram.network.bridge.MtprotoClient

interface CommerceStore : Store<CommerceStore.Intent, CommerceStore.State, Nothing> {
    sealed interface Intent {
        /** Runs one real commerce call; [label] names the section in the result. */
        class Run(
            val label: String,
            val action: suspend (MtprotoClient) -> Outcome<*>,
        ) : Intent

        /** Named failure for steps that need an external service. */
        data class Failed(val message: String) : Intent
    }

    data class State(
        val loading: Boolean = false,
        val operationId: Long = 0L,
        val error: String? = null,
        val rejectedError: String? = null,
        val resultLabel: String? = null,
        val resultText: String? = null,
        val rows: List<CommerceRow> = emptyList(),
        val openUrl: String? = null,
        val paymentForm: PaymentForm? = null,
    )
}

internal class CommerceStoreFactory(
    private val factory: StoreFactory,
    private val client: MtprotoClient,
) {
    fun create(): CommerceStore = object : CommerceStore,
        Store<CommerceStore.Intent, CommerceStore.State, Nothing> by factory.create(
            name = "CommerceStore",
            initialState = CommerceStore.State(),
            executorFactory = { Executor() },
            reducer = Reducer<CommerceStore.State, CommerceStore.State> { it },
        ) {}

    private inner class Executor :
        CoroutineExecutor<CommerceStore.Intent, Nothing, CommerceStore.State, CommerceStore.State, Nothing>() {
        private var nextOperationId = 0L

        override fun executeIntent(intent: CommerceStore.Intent) {
            when (intent) {
                is CommerceStore.Intent.Failed -> {
                    // A named failure never cancels or clears the loading
                    // state of another operation that is still running.
                    if (state().loading) {
                        dispatch(state().copy(rejectedError = intent.message))
                    } else {
                        dispatch(
                            state().copy(
                                loading = false,
                                error = intent.message,
                                rejectedError = null,
                                openUrl = null,
                            ),
                        )
                    }
                }

                is CommerceStore.Intent.Run -> {
                    if (state().loading) {
                        dispatch(
                            state().copy(
                                rejectedError = "FAILED ${intent.label}: another commerce " +
                                    "operation is still running",
                            ),
                        )
                        return
                    }
                    val operationId = ++nextOperationId
                    dispatch(
                        state().copy(
                            loading = true,
                            operationId = operationId,
                            error = null,
                            rejectedError = null,
                            resultLabel = intent.label,
                            resultText = null,
                            rows = emptyList(),
                            openUrl = null,
                            paymentForm = null,
                        ),
                    )
                    scope.launch {
                        when (val result = intent.action(client)) {
                            is Outcome.Ok -> {
                                // Only the operation that owns the current
                                // token may publish its snapshot.
                                if (state().operationId == operationId) {
                                    dispatch(describe(state(), result.value))
                                }
                            }

                            is Outcome.Err -> {
                                if (state().operationId == operationId) {
                                    dispatch(
                                        state().copy(
                                            loading = false,
                                            error = result.message,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        private fun describe(
            current: CommerceStore.State,
            value: Any?,
        ): CommerceStore.State = when (value) {
            is StarsStatus -> current.copy(
                loading = false,
                resultText = "balance=${value.balance} nanos=${value.nanos} ton=${value.ton}" +
                    (value.nextOffset?.let { " next_offset=$it" } ?: ""),
                rows = value.rows,
            )

            is PaymentForm -> current.copy(
                loading = false,
                resultText = "form_id=${value.formId} kind=${value.kind} " +
                    "total=${value.total} ${value.currency} title=${value.title} " +
                    "needs_name=${value.needsName} needs_phone=${value.needsPhone} " +
                    "needs_email=${value.needsEmail} needs_shipping=${value.needsShipping} " +
                    "flexible=${value.flexible} password_missing=${value.passwordMissing}",
                rows = value.prices + value.savedCredentials,
                openUrl = value.url.takeIf { it.isNotEmpty() && value.kind != "provider" },
                paymentForm = value,
            )

            is ValidatedPaymentInfo -> current.copy(
                loading = false,
                resultText = "requested_info_id=${value.id}",
                rows = value.shippingOptions,
            )

            is PaymentResult -> current.copy(
                loading = false,
                resultText = value.kind,
                openUrl = value.url,
            )

            is BotWebView -> if (value.url.isBlank()) {
                current.copy(
                    loading = false,
                    error = "FAILED webview-url: server returned an empty WebView URL",
                    resultText = null,
                    openUrl = null,
                )
            } else {
                current.copy(
                    loading = false,
                    resultText = "query_id=${value.queryId} fullsize=${value.fullsize}",
                    openUrl = value.url,
                )
            }

            is CommerceRow -> current.copy(
                loading = false,
                resultText = null,
                rows = listOf(value),
            )

            is List<*> -> current.copy(
                loading = false,
                resultText = null,
                rows = value.filterIsInstance<CommerceRow>(),
            )

            is Boolean -> if (value) {
                current.copy(loading = false, resultText = "true")
            } else {
                current.copy(
                    loading = false,
                    error = "FAILED ${current.resultLabel ?: "commerce"}: server returned false",
                    resultText = null,
                )
            }

            else -> current.copy(loading = false, resultText = value?.toString() ?: "ok")
        }
    }
}
