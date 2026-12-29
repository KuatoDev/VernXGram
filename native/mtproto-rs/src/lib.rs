//! Android UniFFI surface for Monogram (Mono MTProto runtime).
//! https://core.telegram.org/mtproto
//! https://core.telegram.org/api/invoking
//! https://core.telegram.org/api/layers

#![deny(unsafe_code)]

mod api_invoke;
mod bot_menu;
mod bot_ops;
mod commerce;
mod call_dh;
mod calls;
mod chat_themes;
mod chatlist_ops;
mod contacts;
mod dto;
mod error;
mod ffi;
mod group_manage;
mod lottie;
mod nearby;
mod media_creation;
#[cfg(target_os = "android")]
#[allow(unsafe_code)]
mod picker_video;
mod privacy;
mod profile_extras;
mod qr;
mod rich_markdown;
mod stories;
mod secret;
mod secret_chat;
mod text_tools;
mod upstream_features;
#[allow(unsafe_code)]
mod vpx;
mod waveform;

#[cfg(test)]
#[path = "../tests/unit/adapter_boundary_tests.rs"]
mod adapter_boundary_tests;

use mono_proto_types::collections;

pub(crate) use collections::{HashMap, HashMapExt};

pub use chatlist_ops::*;
pub use dto::*;
pub use error::*;
pub use ffi::*;
pub use profile_extras::*;
pub use media_creation::*;
pub use group_manage::*;
pub use qr::QrCodeMatrix;
pub use commerce::*;
pub use bot_ops::*;
pub use secret_chat::{
    SecretChatResultDto, SecretMediaDto, SecretPlainMessageDto, SecretProcessResultDto,
    SecretSendResultDto,
};
pub use text_tools::*;
pub use upstream_features::*;

uniffi::setup_scaffolding!();
