package id.vern.zetagram.core.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Accessible
import androidx.compose.material.icons.automirrored.outlined.AirplaneTicket
import androidx.compose.material.icons.automirrored.outlined.Announcement
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.ContactSupport
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.ForwardToInbox
import androidx.compose.material.icons.automirrored.outlined.Help
import androidx.compose.material.icons.automirrored.outlined.HelpCenter
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.automirrored.outlined.MissedVideoCall
import androidx.compose.material.icons.automirrored.outlined.MultilineChart
import androidx.compose.material.icons.automirrored.outlined.Note
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.ReplyAll
import androidx.compose.material.icons.automirrored.outlined.Rtt
import androidx.compose.material.icons.automirrored.outlined.Rule
import androidx.compose.material.icons.automirrored.outlined.ScheduleSend
import androidx.compose.material.icons.automirrored.outlined.ScreenShare
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AirportShuttle
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Api
import androidx.compose.material.icons.outlined.Architecture
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AreaChart
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AttachEmail
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.BakeryDining
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.Balcony
import androidx.compose.material.icons.outlined.Ballot
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bathtub
import androidx.compose.material.icons.outlined.BeachAccess
import androidx.compose.material.icons.outlined.Bed
import androidx.compose.material.icons.outlined.BedroomParent
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Blender
import androidx.compose.material.icons.outlined.Blind
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.Boy
import androidx.compose.material.icons.outlined.BreakfastDining
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Cabin
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CarRental
import androidx.compose.material.icons.outlined.CarRepair
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CardMembership
import androidx.compose.material.icons.outlined.CardTravel
import androidx.compose.material.icons.outlined.Carpenter
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.CastConnected
import androidx.compose.material.icons.outlined.Castle
import androidx.compose.material.icons.outlined.CatchingPokemon
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Chair
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.ChildFriendly
import androidx.compose.material.icons.outlined.Church
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Commute
import androidx.compose.material.icons.outlined.CompassCalibration
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ConnectedTv
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.ContactEmergency
import androidx.compose.material.icons.outlined.ContactMail
import androidx.compose.material.icons.outlined.ContactPage
import androidx.compose.material.icons.outlined.ContactPhone
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.CorporateFare
import androidx.compose.material.icons.outlined.Cottage
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.CrueltyFree
import androidx.compose.material.icons.outlined.Css
import androidx.compose.material.icons.outlined.CurrencyBitcoin
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Dataset
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Dining
import androidx.compose.material.icons.outlined.DinnerDining
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.DirectionsBoat
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.DirectionsRailway
import androidx.compose.material.icons.outlined.DirectionsSubway
import androidx.compose.material.icons.outlined.Discount
import androidx.compose.material.icons.outlined.DisplaySettings
import androidx.compose.material.icons.outlined.Diversity1
import androidx.compose.material.icons.outlined.Diversity2
import androidx.compose.material.icons.outlined.Diversity3
import androidx.compose.material.icons.outlined.Domain
import androidx.compose.material.icons.outlined.DoorFront
import androidx.compose.material.icons.outlined.Doorbell
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Duo
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Egg
import androidx.compose.material.icons.outlined.Elderly
import androidx.compose.material.icons.outlined.ElectricBike
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.ElectricCar
import androidx.compose.material.icons.outlined.ElectricScooter
import androidx.compose.material.icons.outlined.ElectricalServices
import androidx.compose.material.icons.outlined.Emergency
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.EmojiFlags
import androidx.compose.material.icons.outlined.EmojiFoodBeverage
import androidx.compose.material.icons.outlined.EmojiNature
import androidx.compose.material.icons.outlined.EmojiObjects
import androidx.compose.material.icons.outlined.EmojiPeople
import androidx.compose.material.icons.outlined.EmojiSymbols
import androidx.compose.material.icons.outlined.EmojiTransportation
import androidx.compose.material.icons.outlined.EnergySavingsLeaf
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.Euro
import androidx.compose.material.icons.outlined.EuroSymbol
import androidx.compose.material.icons.outlined.EvStation
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.Fastfood
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Festival
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Fireplace
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.FlightLand
import androidx.compose.material.icons.outlined.FlightTakeoff
import androidx.compose.material.icons.outlined.Flood
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.FoodBank
import androidx.compose.material.icons.outlined.Forest
import androidx.compose.material.icons.outlined.FormatPaint
import androidx.compose.material.icons.outlined.Fort
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Games
import androidx.compose.material.icons.outlined.Garage
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.Girl
import androidx.compose.material.icons.outlined.GolfCourse
import androidx.compose.material.icons.outlined.Grade
import androidx.compose.material.icons.outlined.Grass
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.GroupWork
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Groups2
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Headset
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.HeartBroken
import androidx.compose.material.icons.outlined.Hiking
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.HolidayVillage
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.House
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material.icons.outlined.Html
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.IceSkating
import androidx.compose.material.icons.outlined.Icecream
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Interests
import androidx.compose.material.icons.outlined.Javascript
import androidx.compose.material.icons.outlined.Kayaking
import androidx.compose.material.icons.outlined.KebabDining
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KingBed
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.Landslide
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LightbulbCircle
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Liquor
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.LocalActivity
import androidx.compose.material.icons.outlined.LocalAirport
import androidx.compose.material.icons.outlined.LocalBar
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalDining
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.LocalGroceryStore
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.LocalMall
import androidx.compose.material.icons.outlined.LocalMovies
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.LocalParking
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.LocalPizza
import androidx.compose.material.icons.outlined.LocalPlay
import androidx.compose.material.icons.outlined.LocalPolice
import androidx.compose.material.icons.outlined.LocalPostOffice
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.LocalTaxi
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Loyalty
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.LunchDining
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Man
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.ManageHistory
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.Microwave
import androidx.compose.material.icons.outlined.MilitaryTech
import androidx.compose.material.icons.outlined.ModeEdit
import androidx.compose.material.icons.outlined.MonetizationOn
import androidx.compose.material.icons.outlined.Money
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.MoodBad
import androidx.compose.material.icons.outlined.Moped
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Motorcycle
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Museum
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.MusicVideo
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Nature
import androidx.compose.material.icons.outlined.NaturePeople
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.NoteAlt
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Paragliding
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.PartyMode
import androidx.compose.material.icons.outlined.Payment
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PedalBike
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PeopleAlt
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonPin
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Piano
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Plumbing
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.Pool
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.PregnantWoman
import androidx.compose.material.icons.outlined.PresentToAll
import androidx.compose.material.icons.outlined.PriceChange
import androidx.compose.material.icons.outlined.PriceCheck
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.PsychologyAlt
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.Quickreply
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.RamenDining
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RemoveShoppingCart
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material.icons.outlined.Rocket
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.RollerSkating
import androidx.compose.material.icons.outlined.Roofing
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Rowing
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.RvHookup
import androidx.compose.material.icons.outlined.Sailing
import androidx.compose.material.icons.outlined.Satellite
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.ScubaDiving
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.SentimentDissatisfied
import androidx.compose.material.icons.outlined.SentimentNeutral
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.SentimentVeryDissatisfied
import androidx.compose.material.icons.outlined.SentimentVerySatisfied
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SettingsSuggest
import androidx.compose.material.icons.outlined.SevereCold
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Shop
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.ShoppingCartCheckout
import androidx.compose.material.icons.outlined.Shower
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Sick
import androidx.compose.material.icons.outlined.SignLanguage
import androidx.compose.material.icons.outlined.SingleBed
import androidx.compose.material.icons.outlined.Skateboarding
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.Snowboarding
import androidx.compose.material.icons.outlined.SolarPower
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Speaker
import androidx.compose.material.icons.outlined.Sports
import androidx.compose.material.icons.outlined.SportsBar
import androidx.compose.material.icons.outlined.SportsBaseball
import androidx.compose.material.icons.outlined.SportsBasketball
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SportsFootball
import androidx.compose.material.icons.outlined.SportsGolf
import androidx.compose.material.icons.outlined.SportsHandball
import androidx.compose.material.icons.outlined.SportsHockey
import androidx.compose.material.icons.outlined.SportsMartialArts
import androidx.compose.material.icons.outlined.SportsMma
import androidx.compose.material.icons.outlined.SportsMotorsports
import androidx.compose.material.icons.outlined.SportsRugby
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.SportsTennis
import androidx.compose.material.icons.outlined.SportsVolleyball
import androidx.compose.material.icons.outlined.StackedBarChart
import androidx.compose.material.icons.outlined.Stadium
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.Subway
import androidx.compose.material.icons.outlined.SupervisorAccount
import androidx.compose.material.icons.outlined.Support
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Surfing
import androidx.compose.material.icons.outlined.Synagogue
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TableBar
import androidx.compose.material.icons.outlined.TableRestaurant
import androidx.compose.material.icons.outlined.Tablet
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.TagFaces
import androidx.compose.material.icons.outlined.TakeoutDining
import androidx.compose.material.icons.outlined.Task
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.TempleBuddhist
import androidx.compose.material.icons.outlined.TempleHindu
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material.icons.outlined.Theaters
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.ThumbsUpDown
import androidx.compose.material.icons.outlined.Thunderstorm
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Tornado
import androidx.compose.material.icons.outlined.Tour
import androidx.compose.material.icons.outlined.Toys
import androidx.compose.material.icons.outlined.Traffic
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Tram
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tsunami
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Vaccines
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.VideoCall
import androidx.compose.material.icons.outlined.VideoChat
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideogameAsset
import androidx.compose.material.icons.outlined.Villa
import androidx.compose.material.icons.outlined.VoiceChat
import androidx.compose.material.icons.outlined.Voicemail
import androidx.compose.material.icons.outlined.Volcano
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.outlined.Water
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WaterfallChart
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material.icons.outlined.WbCloudy
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WindPower
import androidx.compose.material.icons.outlined.WineBar
import androidx.compose.material.icons.outlined.Woman
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.outlined.Yard
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Icons a chat folder can carry, picked locally per folder. These are Material icons
 * from the extended set the app already depends on: the original choices first, then a
 * broad alphabetical catalog the picker can search by name. Entry names are the stored
 * preference values, so existing entries keep their names and icons exactly; new icons
 * are only ever appended. [Forum] is the default every folder starts with. This is a
 * local display choice only: nothing is sent to the server for it, and it is not the
 * removed server folder emoji.
 */
enum class FolderIcon {
    Forum,
    Chat,
    ChatBubble,
    Groups,
    Person,
    Contacts,
    Favorite,
    Bookmark,
    PushPin,
    Campaign,
    SmartToy,
    Emoji,
    Interests,
    Sparkles,
    Palette,
    Music,
    Photos,
    Video,
    Mic,
    Poll,
    Tag,
    Folder,
    Notifications,
    Schedule,
    Place,
    Public,
    Language,
    Code,
    Science,
    Casino,
    Checklist,
    Article,
    Link,
    Lock,
    Chart,
    Quiz,
    Shop,
    Map,
    Premium,
    Email,
    Gif,
    AcUnit,
    Accessibility,
    Accessible,
    AccountBalance,
    AccountBalanceWallet,
    AccountCircle,
    AccountTree,
    AddComment,
    AddShoppingCart,
    AdminPanelSettings,
    AirplaneTicket,
    AirportShuttle,
    Alarm,
    Album,
    Analytics,
    Animation,
    Announcement,
    Apartment,
    Api,
    Architecture,
    Archive,
    AreaChart,
    Assessment,
    Assignment,
    AttachEmail,
    AttachFile,
    AttachMoney,
    Audiotrack,
    AutoFixHigh,
    AutoStories,
    Backup,
    Badge,
    BakeryDining,
    Balance,
    Balcony,
    Ballot,
    Bathtub,
    BeachAccess,
    Bed,
    BedroomParent,
    Bedtime,
    Blender,
    Blind,
    Bluetooth,
    Bolt,
    Book,
    Bookmarks,
    BorderColor,
    Boy,
    BreakfastDining,
    Brush,
    BubbleChart,
    BugReport,
    Build,
    Business,
    BusinessCenter,
    Cabin,
    Cake,
    Calculate,
    CalendarMonth,
    Call,
    CallEnd,
    CarRental,
    CarRepair,
    CardGiftcard,
    CardMembership,
    CardTravel,
    Carpenter,
    Cast,
    CastConnected,
    Castle,
    CatchingPokemon,
    Category,
    Celebration,
    Chair,
    CheckCircle,
    ChildCare,
    ChildFriendly,
    Church,
    CleaningServices,
    Cloud,
    CloudDownload,
    CloudSync,
    CloudUpload,
    Coffee,
    Collections,
    ColorLens,
    Comment,
    Commute,
    CompassCalibration,
    Computer,
    ConnectedTv,
    Construction,
    ContactEmergency,
    ContactMail,
    ContactPage,
    ContactPhone,
    ContactSupport,
    ContentCopy,
    Cookie,
    CorporateFare,
    Cottage,
    Create,
    CreditCard,
    CrueltyFree,
    Css,
    CurrencyBitcoin,
    CurrencyExchange,
    DarkMode,
    DataObject,
    DataUsage,
    Dataset,
    DateRange,
    Description,
    DeveloperMode,
    Devices,
    Dialpad,
    Dining,
    DinnerDining,
    Directions,
    DirectionsBike,
    DirectionsBoat,
    DirectionsBus,
    DirectionsCar,
    DirectionsRailway,
    DirectionsRun,
    DirectionsSubway,
    DirectionsWalk,
    Discount,
    DisplaySettings,
    Diversity1,
    Diversity2,
    Diversity3,
    Domain,
    DoorFront,
    Doorbell,
    Download,
    Draw,
    Duo,
    Eco,
    Edit,
    Egg,
    Elderly,
    ElectricBike,
    ElectricBolt,
    ElectricCar,
    ElectricScooter,
    ElectricalServices,
    Emergency,
    EmojiEvents,
    EmojiFlags,
    EmojiFoodBeverage,
    EmojiNature,
    EmojiObjects,
    EmojiPeople,
    EmojiSymbols,
    EmojiTransportation,
    EnergySavingsLeaf,
    Engineering,
    Euro,
    EuroSymbol,
    EvStation,
    Event,
    EventAvailable,
    EventNote,
    Explore,
    Extension,
    Face,
    FactCheck,
    FamilyRestroom,
    Fastfood,
    FavoriteBorder,
    Festival,
    Fingerprint,
    Fireplace,
    FitnessCenter,
    FlashOn,
    FlashlightOn,
    Flight,
    FlightLand,
    FlightTakeoff,
    Flood,
    FolderOpen,
    FolderShared,
    FolderZip,
    FoodBank,
    Forest,
    FormatPaint,
    Fort,
    ForwardToInbox,
    Functions,
    Gamepad,
    Games,
    Garage,
    Gavel,
    Girl,
    GolfCourse,
    Grade,
    Grass,
    Group,
    GroupAdd,
    GroupWork,
    Groups2,
    Handshake,
    Handyman,
    Headphones,
    Headset,
    HeadsetMic,
    Healing,
    HealthAndSafety,
    Hearing,
    HeartBroken,
    Help,
    HelpCenter,
    Hiking,
    History,
    HistoryEdu,
    HolidayVillage,
    Home,
    Hotel,
    HourglassEmpty,
    House,
    HowToVote,
    Html,
    Hub,
    IceSkating,
    Icecream,
    Image,
    Inbox,
    Info,
    Insights,
    Javascript,
    Kayaking,
    KebabDining,
    Key,
    Keyboard,
    KingBed,
    Kitchen,
    Landslide,
    Laptop,
    Leaderboard,
    LibraryBooks,
    LibraryMusic,
    LightMode,
    Lightbulb,
    LightbulbCircle,
    LinkOff,
    Liquor,
    LiveTv,
    LocalActivity,
    LocalAirport,
    LocalBar,
    LocalCafe,
    LocalDining,
    LocalDrink,
    LocalFireDepartment,
    LocalFlorist,
    LocalGasStation,
    LocalGroceryStore,
    LocalHospital,
    LocalLaundryService,
    LocalLibrary,
    LocalMall,
    LocalMovies,
    LocalOffer,
    LocalParking,
    LocalPharmacy,
    LocalPizza,
    LocalPlay,
    LocalPolice,
    LocalPostOffice,
    LocalShipping,
    LocalTaxi,
    LocationCity,
    LocationOn,
    LockOpen,
    Loop,
    Loyalty,
    Luggage,
    LunchDining,
    Lyrics,
    Mail,
    MailOutline,
    Man,
    ManageAccounts,
    ManageHistory,
    MedicalServices,
    Medication,
    Memory,
    MenuBook,
    Message,
    MicNone,
    Microwave,
    MilitaryTech,
    MissedVideoCall,
    ModeEdit,
    MonetizationOn,
    Money,
    Monitor,
    Mood,
    MoodBad,
    Moped,
    Mosque,
    Motorcycle,
    Mouse,
    Movie,
    MovieCreation,
    MultilineChart,
    Museum,
    MusicVideo,
    MyLocation,
    Nature,
    NaturePeople,
    NearMe,
    Newspaper,
    Nfc,
    NightsStay,
    Note,
    NoteAlt,
    OndemandVideo,
    Paid,
    Paragliding,
    Park,
    PartyMode,
    Payment,
    Payments,
    PedalBike,
    People,
    PeopleAlt,
    Percent,
    PersonAdd,
    PersonPin,
    PersonSearch,
    Pets,
    Phone,
    PhoneAndroid,
    PhoneIphone,
    Photo,
    PhotoAlbum,
    PhotoCamera,
    Piano,
    PieChart,
    PinDrop,
    PlayArrow,
    PlaylistPlay,
    Plumbing,
    Podcasts,
    PointOfSale,
    Policy,
    Pool,
    PrecisionManufacturing,
    PregnantWoman,
    PresentToAll,
    PriceChange,
    PriceCheck,
    Print,
    PrivacyTip,
    Psychology,
    PsychologyAlt,
    QrCode,
    QrCodeScanner,
    QueryStats,
    QuestionAnswer,
    Quickreply,
    Radio,
    RamenDining,
    Receipt,
    ReceiptLong,
    RecordVoiceOver,
    Redeem,
    Refresh,
    RemoveShoppingCart,
    Repeat,
    Reply,
    ReplyAll,
    Report,
    Restaurant,
    RestaurantMenu,
    Rocket,
    RocketLaunch,
    RollerSkating,
    Roofing,
    Route,
    Router,
    Rowing,
    RssFeed,
    Rtt,
    Rule,
    RvHookup,
    Sailing,
    Satellite,
    SatelliteAlt,
    Savings,
    Scale,
    ScheduleSend,
    School,
    ScreenShare,
    ScubaDiving,
    Search,
    Security,
    SelfImprovement,
    Sell,
    SentimentDissatisfied,
    SentimentNeutral,
    SentimentSatisfied,
    SentimentVeryDissatisfied,
    SentimentVerySatisfied,
    Settings,
    SettingsSuggest,
    SevereCold,
    Share,
    Shield,
    ShoppingBag,
    ShoppingBasket,
    ShoppingCart,
    ShoppingCartCheckout,
    ShowChart,
    Shower,
    Shuffle,
    Sick,
    SignLanguage,
    SingleBed,
    Skateboarding,
    Smartphone,
    Sms,
    Snooze,
    Snowboarding,
    SolarPower,
    SoupKitchen,
    Spa,
    Speaker,
    Sports,
    SportsBar,
    SportsBaseball,
    SportsBasketball,
    SportsCricket,
    SportsEsports,
    SportsFootball,
    SportsGolf,
    SportsHandball,
    SportsHockey,
    SportsMartialArts,
    SportsMma,
    SportsMotorsports,
    SportsRugby,
    SportsSoccer,
    SportsTennis,
    SportsVolleyball,
    StackedBarChart,
    Stadium,
    Star,
    StarBorder,
    Storage,
    Store,
    Storefront,
    Subscriptions,
    Subway,
    SupervisorAccount,
    Support,
    SupportAgent,
    Surfing,
    Synagogue,
    Sync,
    TableBar,
    TableRestaurant,
    Tablet,
    TagFaces,
    TakeoutDining,
    Task,
    TaskAlt,
    TempleBuddhist,
    TempleHindu,
    Terminal,
    TheaterComedy,
    Theaters,
    Thermostat,
    ThumbDown,
    ThumbUp,
    ThumbsUpDown,
    Thunderstorm,
    Timeline,
    Timer,
    Today,
    Tornado,
    Tour,
    Toys,
    Traffic,
    Train,
    Tram,
    Translate,
    TravelExplore,
    TrendingDown,
    TrendingUp,
    Tsunami,
    Tune,
    Tv,
    TwoWheeler,
    Umbrella,
    Upload,
    Vaccines,
    Verified,
    VerifiedUser,
    VideoCall,
    VideoChat,
    VideoFile,
    VideoLibrary,
    VideogameAsset,
    Villa,
    VoiceChat,
    Voicemail,
    Volcano,
    VolunteerActivism,
    VpnKey,
    Wallet,
    Wallpaper,
    Warning,
    WarningAmber,
    Watch,
    WatchLater,
    Water,
    WaterDrop,
    WaterfallChart,
    Waves,
    WbCloudy,
    WbSunny,
    Whatshot,
    Wifi,
    WindPower,
    WineBar,
    Woman,
    WorkOutline,
    Yard,
    ;

    val imageVector: ImageVector
        get() = when (this) {
            Forum -> Icons.Outlined.Forum
            Chat -> Icons.AutoMirrored.Outlined.Chat
            ChatBubble -> Icons.Outlined.ChatBubbleOutline
            Groups -> Icons.Outlined.Groups
            Person -> Icons.Outlined.Person
            Contacts -> Icons.Outlined.Contacts
            Favorite -> Icons.Outlined.Favorite
            Bookmark -> Icons.Outlined.Bookmark
            PushPin -> Icons.Outlined.PushPin
            Campaign -> Icons.Outlined.Campaign
            SmartToy -> Icons.Outlined.SmartToy
            Emoji -> Icons.Outlined.EmojiEmotions
            Interests -> Icons.Outlined.Interests
            Sparkles -> Icons.Outlined.AutoAwesome
            Palette -> Icons.Outlined.Palette
            Music -> Icons.Outlined.MusicNote
            Photos -> Icons.Outlined.PhotoLibrary
            Video -> Icons.Outlined.Videocam
            Mic -> Icons.Outlined.Mic
            Poll -> Icons.Outlined.Poll
            Tag -> Icons.Outlined.Tag
            Folder -> Icons.Outlined.Folder
            Notifications -> Icons.Outlined.Notifications
            Schedule -> Icons.Outlined.Schedule
            Place -> Icons.Outlined.Place
            Public -> Icons.Outlined.Public
            Language -> Icons.Outlined.Language
            Code -> Icons.Outlined.Code
            Science -> Icons.Outlined.Science
            Casino -> Icons.Outlined.Casino
            Checklist -> Icons.Outlined.Checklist
            Article -> Icons.AutoMirrored.Outlined.Article
            Link -> Icons.Outlined.Link
            Lock -> Icons.Outlined.Lock
            Chart -> Icons.Outlined.BarChart
            Quiz -> Icons.Outlined.Quiz
            Shop -> Icons.Outlined.Shop
            Map -> Icons.Outlined.Map
            Premium -> Icons.Outlined.WorkspacePremium
            Email -> Icons.Outlined.AlternateEmail
            Gif -> Icons.Outlined.GifBox
            AcUnit -> Icons.Outlined.AcUnit
            Accessibility -> Icons.Outlined.Accessibility
            Accessible -> Icons.AutoMirrored.Outlined.Accessible
            AccountBalance -> Icons.Outlined.AccountBalance
            AccountBalanceWallet -> Icons.Outlined.AccountBalanceWallet
            AccountCircle -> Icons.Outlined.AccountCircle
            AccountTree -> Icons.Outlined.AccountTree
            AddComment -> Icons.Outlined.AddComment
            AddShoppingCart -> Icons.Outlined.AddShoppingCart
            AdminPanelSettings -> Icons.Outlined.AdminPanelSettings
            AirplaneTicket -> Icons.AutoMirrored.Outlined.AirplaneTicket
            AirportShuttle -> Icons.Outlined.AirportShuttle
            Alarm -> Icons.Outlined.Alarm
            Album -> Icons.Outlined.Album
            Analytics -> Icons.Outlined.Analytics
            Animation -> Icons.Outlined.Animation
            Announcement -> Icons.AutoMirrored.Outlined.Announcement
            Apartment -> Icons.Outlined.Apartment
            Api -> Icons.Outlined.Api
            Architecture -> Icons.Outlined.Architecture
            Archive -> Icons.Outlined.Archive
            AreaChart -> Icons.Outlined.AreaChart
            Assessment -> Icons.Outlined.Assessment
            Assignment -> Icons.AutoMirrored.Outlined.Assignment
            AttachEmail -> Icons.Outlined.AttachEmail
            AttachFile -> Icons.Outlined.AttachFile
            AttachMoney -> Icons.Outlined.AttachMoney
            Audiotrack -> Icons.Outlined.Audiotrack
            AutoFixHigh -> Icons.Outlined.AutoFixHigh
            AutoStories -> Icons.Outlined.AutoStories
            Backup -> Icons.Outlined.Backup
            Badge -> Icons.Outlined.Badge
            BakeryDining -> Icons.Outlined.BakeryDining
            Balance -> Icons.Outlined.Balance
            Balcony -> Icons.Outlined.Balcony
            Ballot -> Icons.Outlined.Ballot
            Bathtub -> Icons.Outlined.Bathtub
            BeachAccess -> Icons.Outlined.BeachAccess
            Bed -> Icons.Outlined.Bed
            BedroomParent -> Icons.Outlined.BedroomParent
            Bedtime -> Icons.Outlined.Bedtime
            Blender -> Icons.Outlined.Blender
            Blind -> Icons.Outlined.Blind
            Bluetooth -> Icons.Outlined.Bluetooth
            Bolt -> Icons.Outlined.Bolt
            Book -> Icons.Outlined.Book
            Bookmarks -> Icons.Outlined.Bookmarks
            BorderColor -> Icons.Outlined.BorderColor
            Boy -> Icons.Outlined.Boy
            BreakfastDining -> Icons.Outlined.BreakfastDining
            Brush -> Icons.Outlined.Brush
            BubbleChart -> Icons.Outlined.BubbleChart
            BugReport -> Icons.Outlined.BugReport
            Build -> Icons.Outlined.Build
            Business -> Icons.Outlined.Business
            BusinessCenter -> Icons.Outlined.BusinessCenter
            Cabin -> Icons.Outlined.Cabin
            Cake -> Icons.Outlined.Cake
            Calculate -> Icons.Outlined.Calculate
            CalendarMonth -> Icons.Outlined.CalendarMonth
            Call -> Icons.Outlined.Call
            CallEnd -> Icons.Outlined.CallEnd
            CarRental -> Icons.Outlined.CarRental
            CarRepair -> Icons.Outlined.CarRepair
            CardGiftcard -> Icons.Outlined.CardGiftcard
            CardMembership -> Icons.Outlined.CardMembership
            CardTravel -> Icons.Outlined.CardTravel
            Carpenter -> Icons.Outlined.Carpenter
            Cast -> Icons.Outlined.Cast
            CastConnected -> Icons.Outlined.CastConnected
            Castle -> Icons.Outlined.Castle
            CatchingPokemon -> Icons.Outlined.CatchingPokemon
            Category -> Icons.Outlined.Category
            Celebration -> Icons.Outlined.Celebration
            Chair -> Icons.Outlined.Chair
            CheckCircle -> Icons.Outlined.CheckCircle
            ChildCare -> Icons.Outlined.ChildCare
            ChildFriendly -> Icons.Outlined.ChildFriendly
            Church -> Icons.Outlined.Church
            CleaningServices -> Icons.Outlined.CleaningServices
            Cloud -> Icons.Outlined.Cloud
            CloudDownload -> Icons.Outlined.CloudDownload
            CloudSync -> Icons.Outlined.CloudSync
            CloudUpload -> Icons.Outlined.CloudUpload
            Coffee -> Icons.Outlined.Coffee
            Collections -> Icons.Outlined.Collections
            ColorLens -> Icons.Outlined.ColorLens
            Comment -> Icons.AutoMirrored.Outlined.Comment
            Commute -> Icons.Outlined.Commute
            CompassCalibration -> Icons.Outlined.CompassCalibration
            Computer -> Icons.Outlined.Computer
            ConnectedTv -> Icons.Outlined.ConnectedTv
            Construction -> Icons.Outlined.Construction
            ContactEmergency -> Icons.Outlined.ContactEmergency
            ContactMail -> Icons.Outlined.ContactMail
            ContactPage -> Icons.Outlined.ContactPage
            ContactPhone -> Icons.Outlined.ContactPhone
            ContactSupport -> Icons.AutoMirrored.Outlined.ContactSupport
            ContentCopy -> Icons.Outlined.ContentCopy
            Cookie -> Icons.Outlined.Cookie
            CorporateFare -> Icons.Outlined.CorporateFare
            Cottage -> Icons.Outlined.Cottage
            Create -> Icons.Outlined.Create
            CreditCard -> Icons.Outlined.CreditCard
            CrueltyFree -> Icons.Outlined.CrueltyFree
            Css -> Icons.Outlined.Css
            CurrencyBitcoin -> Icons.Outlined.CurrencyBitcoin
            CurrencyExchange -> Icons.Outlined.CurrencyExchange
            DarkMode -> Icons.Outlined.DarkMode
            DataObject -> Icons.Outlined.DataObject
            DataUsage -> Icons.Outlined.DataUsage
            Dataset -> Icons.Outlined.Dataset
            DateRange -> Icons.Outlined.DateRange
            Description -> Icons.Outlined.Description
            DeveloperMode -> Icons.Outlined.DeveloperMode
            Devices -> Icons.Outlined.Devices
            Dialpad -> Icons.Outlined.Dialpad
            Dining -> Icons.Outlined.Dining
            DinnerDining -> Icons.Outlined.DinnerDining
            Directions -> Icons.Outlined.Directions
            DirectionsBike -> Icons.AutoMirrored.Outlined.DirectionsBike
            DirectionsBoat -> Icons.Outlined.DirectionsBoat
            DirectionsBus -> Icons.Outlined.DirectionsBus
            DirectionsCar -> Icons.Outlined.DirectionsCar
            DirectionsRailway -> Icons.Outlined.DirectionsRailway
            DirectionsRun -> Icons.AutoMirrored.Outlined.DirectionsRun
            DirectionsSubway -> Icons.Outlined.DirectionsSubway
            DirectionsWalk -> Icons.AutoMirrored.Outlined.DirectionsWalk
            Discount -> Icons.Outlined.Discount
            DisplaySettings -> Icons.Outlined.DisplaySettings
            Diversity1 -> Icons.Outlined.Diversity1
            Diversity2 -> Icons.Outlined.Diversity2
            Diversity3 -> Icons.Outlined.Diversity3
            Domain -> Icons.Outlined.Domain
            DoorFront -> Icons.Outlined.DoorFront
            Doorbell -> Icons.Outlined.Doorbell
            Download -> Icons.Outlined.Download
            Draw -> Icons.Outlined.Draw
            Duo -> Icons.Outlined.Duo
            Eco -> Icons.Outlined.Eco
            Edit -> Icons.Outlined.Edit
            Egg -> Icons.Outlined.Egg
            Elderly -> Icons.Outlined.Elderly
            ElectricBike -> Icons.Outlined.ElectricBike
            ElectricBolt -> Icons.Outlined.ElectricBolt
            ElectricCar -> Icons.Outlined.ElectricCar
            ElectricScooter -> Icons.Outlined.ElectricScooter
            ElectricalServices -> Icons.Outlined.ElectricalServices
            Emergency -> Icons.Outlined.Emergency
            EmojiEvents -> Icons.Outlined.EmojiEvents
            EmojiFlags -> Icons.Outlined.EmojiFlags
            EmojiFoodBeverage -> Icons.Outlined.EmojiFoodBeverage
            EmojiNature -> Icons.Outlined.EmojiNature
            EmojiObjects -> Icons.Outlined.EmojiObjects
            EmojiPeople -> Icons.Outlined.EmojiPeople
            EmojiSymbols -> Icons.Outlined.EmojiSymbols
            EmojiTransportation -> Icons.Outlined.EmojiTransportation
            EnergySavingsLeaf -> Icons.Outlined.EnergySavingsLeaf
            Engineering -> Icons.Outlined.Engineering
            Euro -> Icons.Outlined.Euro
            EuroSymbol -> Icons.Outlined.EuroSymbol
            EvStation -> Icons.Outlined.EvStation
            Event -> Icons.Outlined.Event
            EventAvailable -> Icons.Outlined.EventAvailable
            EventNote -> Icons.AutoMirrored.Outlined.EventNote
            Explore -> Icons.Outlined.Explore
            Extension -> Icons.Outlined.Extension
            Face -> Icons.Outlined.Face
            FactCheck -> Icons.AutoMirrored.Outlined.FactCheck
            FamilyRestroom -> Icons.Outlined.FamilyRestroom
            Fastfood -> Icons.Outlined.Fastfood
            FavoriteBorder -> Icons.Outlined.FavoriteBorder
            Festival -> Icons.Outlined.Festival
            Fingerprint -> Icons.Outlined.Fingerprint
            Fireplace -> Icons.Outlined.Fireplace
            FitnessCenter -> Icons.Outlined.FitnessCenter
            FlashOn -> Icons.Outlined.FlashOn
            FlashlightOn -> Icons.Outlined.FlashlightOn
            Flight -> Icons.Outlined.Flight
            FlightLand -> Icons.Outlined.FlightLand
            FlightTakeoff -> Icons.Outlined.FlightTakeoff
            Flood -> Icons.Outlined.Flood
            FolderOpen -> Icons.Outlined.FolderOpen
            FolderShared -> Icons.Outlined.FolderShared
            FolderZip -> Icons.Outlined.FolderZip
            FoodBank -> Icons.Outlined.FoodBank
            Forest -> Icons.Outlined.Forest
            FormatPaint -> Icons.Outlined.FormatPaint
            Fort -> Icons.Outlined.Fort
            ForwardToInbox -> Icons.AutoMirrored.Outlined.ForwardToInbox
            Functions -> Icons.Outlined.Functions
            Gamepad -> Icons.Outlined.Gamepad
            Games -> Icons.Outlined.Games
            Garage -> Icons.Outlined.Garage
            Gavel -> Icons.Outlined.Gavel
            Girl -> Icons.Outlined.Girl
            GolfCourse -> Icons.Outlined.GolfCourse
            Grade -> Icons.Outlined.Grade
            Grass -> Icons.Outlined.Grass
            Group -> Icons.Outlined.Group
            GroupAdd -> Icons.Outlined.GroupAdd
            GroupWork -> Icons.Outlined.GroupWork
            Groups2 -> Icons.Outlined.Groups2
            Handshake -> Icons.Outlined.Handshake
            Handyman -> Icons.Outlined.Handyman
            Headphones -> Icons.Outlined.Headphones
            Headset -> Icons.Outlined.Headset
            HeadsetMic -> Icons.Outlined.HeadsetMic
            Healing -> Icons.Outlined.Healing
            HealthAndSafety -> Icons.Outlined.HealthAndSafety
            Hearing -> Icons.Outlined.Hearing
            HeartBroken -> Icons.Outlined.HeartBroken
            Help -> Icons.AutoMirrored.Outlined.Help
            HelpCenter -> Icons.AutoMirrored.Outlined.HelpCenter
            Hiking -> Icons.Outlined.Hiking
            History -> Icons.Outlined.History
            HistoryEdu -> Icons.Outlined.HistoryEdu
            HolidayVillage -> Icons.Outlined.HolidayVillage
            Home -> Icons.Outlined.Home
            Hotel -> Icons.Outlined.Hotel
            HourglassEmpty -> Icons.Outlined.HourglassEmpty
            House -> Icons.Outlined.House
            HowToVote -> Icons.Outlined.HowToVote
            Html -> Icons.Outlined.Html
            Hub -> Icons.Outlined.Hub
            IceSkating -> Icons.Outlined.IceSkating
            Icecream -> Icons.Outlined.Icecream
            Image -> Icons.Outlined.Image
            Inbox -> Icons.Outlined.Inbox
            Info -> Icons.Outlined.Info
            Insights -> Icons.Outlined.Insights
            Javascript -> Icons.Outlined.Javascript
            Kayaking -> Icons.Outlined.Kayaking
            KebabDining -> Icons.Outlined.KebabDining
            Key -> Icons.Outlined.Key
            Keyboard -> Icons.Outlined.Keyboard
            KingBed -> Icons.Outlined.KingBed
            Kitchen -> Icons.Outlined.Kitchen
            Landslide -> Icons.Outlined.Landslide
            Laptop -> Icons.Outlined.Laptop
            Leaderboard -> Icons.Outlined.Leaderboard
            LibraryBooks -> Icons.AutoMirrored.Outlined.LibraryBooks
            LibraryMusic -> Icons.Outlined.LibraryMusic
            LightMode -> Icons.Outlined.LightMode
            Lightbulb -> Icons.Outlined.Lightbulb
            LightbulbCircle -> Icons.Outlined.LightbulbCircle
            LinkOff -> Icons.Outlined.LinkOff
            Liquor -> Icons.Outlined.Liquor
            LiveTv -> Icons.Outlined.LiveTv
            LocalActivity -> Icons.Outlined.LocalActivity
            LocalAirport -> Icons.Outlined.LocalAirport
            LocalBar -> Icons.Outlined.LocalBar
            LocalCafe -> Icons.Outlined.LocalCafe
            LocalDining -> Icons.Outlined.LocalDining
            LocalDrink -> Icons.Outlined.LocalDrink
            LocalFireDepartment -> Icons.Outlined.LocalFireDepartment
            LocalFlorist -> Icons.Outlined.LocalFlorist
            LocalGasStation -> Icons.Outlined.LocalGasStation
            LocalGroceryStore -> Icons.Outlined.LocalGroceryStore
            LocalHospital -> Icons.Outlined.LocalHospital
            LocalLaundryService -> Icons.Outlined.LocalLaundryService
            LocalLibrary -> Icons.Outlined.LocalLibrary
            LocalMall -> Icons.Outlined.LocalMall
            LocalMovies -> Icons.Outlined.LocalMovies
            LocalOffer -> Icons.Outlined.LocalOffer
            LocalParking -> Icons.Outlined.LocalParking
            LocalPharmacy -> Icons.Outlined.LocalPharmacy
            LocalPizza -> Icons.Outlined.LocalPizza
            LocalPlay -> Icons.Outlined.LocalPlay
            LocalPolice -> Icons.Outlined.LocalPolice
            LocalPostOffice -> Icons.Outlined.LocalPostOffice
            LocalShipping -> Icons.Outlined.LocalShipping
            LocalTaxi -> Icons.Outlined.LocalTaxi
            LocationCity -> Icons.Outlined.LocationCity
            LocationOn -> Icons.Outlined.LocationOn
            LockOpen -> Icons.Outlined.LockOpen
            Loop -> Icons.Outlined.Loop
            Loyalty -> Icons.Outlined.Loyalty
            Luggage -> Icons.Outlined.Luggage
            LunchDining -> Icons.Outlined.LunchDining
            Lyrics -> Icons.Outlined.Lyrics
            Mail -> Icons.Outlined.Mail
            MailOutline -> Icons.Outlined.MailOutline
            Man -> Icons.Outlined.Man
            ManageAccounts -> Icons.Outlined.ManageAccounts
            ManageHistory -> Icons.Outlined.ManageHistory
            MedicalServices -> Icons.Outlined.MedicalServices
            Medication -> Icons.Outlined.Medication
            Memory -> Icons.Outlined.Memory
            MenuBook -> Icons.AutoMirrored.Outlined.MenuBook
            Message -> Icons.AutoMirrored.Outlined.Message
            MicNone -> Icons.Outlined.MicNone
            Microwave -> Icons.Outlined.Microwave
            MilitaryTech -> Icons.Outlined.MilitaryTech
            MissedVideoCall -> Icons.AutoMirrored.Outlined.MissedVideoCall
            ModeEdit -> Icons.Outlined.ModeEdit
            MonetizationOn -> Icons.Outlined.MonetizationOn
            Money -> Icons.Outlined.Money
            Monitor -> Icons.Outlined.Monitor
            Mood -> Icons.Outlined.Mood
            MoodBad -> Icons.Outlined.MoodBad
            Moped -> Icons.Outlined.Moped
            Mosque -> Icons.Outlined.Mosque
            Motorcycle -> Icons.Outlined.Motorcycle
            Mouse -> Icons.Outlined.Mouse
            Movie -> Icons.Outlined.Movie
            MovieCreation -> Icons.Outlined.MovieCreation
            MultilineChart -> Icons.AutoMirrored.Outlined.MultilineChart
            Museum -> Icons.Outlined.Museum
            MusicVideo -> Icons.Outlined.MusicVideo
            MyLocation -> Icons.Outlined.MyLocation
            Nature -> Icons.Outlined.Nature
            NaturePeople -> Icons.Outlined.NaturePeople
            NearMe -> Icons.Outlined.NearMe
            Newspaper -> Icons.Outlined.Newspaper
            Nfc -> Icons.Outlined.Nfc
            NightsStay -> Icons.Outlined.NightsStay
            Note -> Icons.AutoMirrored.Outlined.Note
            NoteAlt -> Icons.Outlined.NoteAlt
            OndemandVideo -> Icons.Outlined.OndemandVideo
            Paid -> Icons.Outlined.Paid
            Paragliding -> Icons.Outlined.Paragliding
            Park -> Icons.Outlined.Park
            PartyMode -> Icons.Outlined.PartyMode
            Payment -> Icons.Outlined.Payment
            Payments -> Icons.Outlined.Payments
            PedalBike -> Icons.Outlined.PedalBike
            People -> Icons.Outlined.People
            PeopleAlt -> Icons.Outlined.PeopleAlt
            Percent -> Icons.Outlined.Percent
            PersonAdd -> Icons.Outlined.PersonAdd
            PersonPin -> Icons.Outlined.PersonPin
            PersonSearch -> Icons.Outlined.PersonSearch
            Pets -> Icons.Outlined.Pets
            Phone -> Icons.Outlined.Phone
            PhoneAndroid -> Icons.Outlined.PhoneAndroid
            PhoneIphone -> Icons.Outlined.PhoneIphone
            Photo -> Icons.Outlined.Photo
            PhotoAlbum -> Icons.Outlined.PhotoAlbum
            PhotoCamera -> Icons.Outlined.PhotoCamera
            Piano -> Icons.Outlined.Piano
            PieChart -> Icons.Outlined.PieChart
            PinDrop -> Icons.Outlined.PinDrop
            PlayArrow -> Icons.Outlined.PlayArrow
            PlaylistPlay -> Icons.AutoMirrored.Outlined.PlaylistPlay
            Plumbing -> Icons.Outlined.Plumbing
            Podcasts -> Icons.Outlined.Podcasts
            PointOfSale -> Icons.Outlined.PointOfSale
            Policy -> Icons.Outlined.Policy
            Pool -> Icons.Outlined.Pool
            PrecisionManufacturing -> Icons.Outlined.PrecisionManufacturing
            PregnantWoman -> Icons.Outlined.PregnantWoman
            PresentToAll -> Icons.Outlined.PresentToAll
            PriceChange -> Icons.Outlined.PriceChange
            PriceCheck -> Icons.Outlined.PriceCheck
            Print -> Icons.Outlined.Print
            PrivacyTip -> Icons.Outlined.PrivacyTip
            Psychology -> Icons.Outlined.Psychology
            PsychologyAlt -> Icons.Outlined.PsychologyAlt
            QrCode -> Icons.Outlined.QrCode
            QrCodeScanner -> Icons.Outlined.QrCodeScanner
            QueryStats -> Icons.Outlined.QueryStats
            QuestionAnswer -> Icons.Outlined.QuestionAnswer
            Quickreply -> Icons.Outlined.Quickreply
            Radio -> Icons.Outlined.Radio
            RamenDining -> Icons.Outlined.RamenDining
            Receipt -> Icons.Outlined.Receipt
            ReceiptLong -> Icons.AutoMirrored.Outlined.ReceiptLong
            RecordVoiceOver -> Icons.Outlined.RecordVoiceOver
            Redeem -> Icons.Outlined.Redeem
            Refresh -> Icons.Outlined.Refresh
            RemoveShoppingCart -> Icons.Outlined.RemoveShoppingCart
            Repeat -> Icons.Outlined.Repeat
            Reply -> Icons.AutoMirrored.Outlined.Reply
            ReplyAll -> Icons.AutoMirrored.Outlined.ReplyAll
            Report -> Icons.Outlined.Report
            Restaurant -> Icons.Outlined.Restaurant
            RestaurantMenu -> Icons.Outlined.RestaurantMenu
            Rocket -> Icons.Outlined.Rocket
            RocketLaunch -> Icons.Outlined.RocketLaunch
            RollerSkating -> Icons.Outlined.RollerSkating
            Roofing -> Icons.Outlined.Roofing
            Route -> Icons.Outlined.Route
            Router -> Icons.Outlined.Router
            Rowing -> Icons.Outlined.Rowing
            RssFeed -> Icons.Outlined.RssFeed
            Rtt -> Icons.AutoMirrored.Outlined.Rtt
            Rule -> Icons.AutoMirrored.Outlined.Rule
            RvHookup -> Icons.Outlined.RvHookup
            Sailing -> Icons.Outlined.Sailing
            Satellite -> Icons.Outlined.Satellite
            SatelliteAlt -> Icons.Outlined.SatelliteAlt
            Savings -> Icons.Outlined.Savings
            Scale -> Icons.Outlined.Scale
            ScheduleSend -> Icons.AutoMirrored.Outlined.ScheduleSend
            School -> Icons.Outlined.School
            ScreenShare -> Icons.AutoMirrored.Outlined.ScreenShare
            ScubaDiving -> Icons.Outlined.ScubaDiving
            Search -> Icons.Outlined.Search
            Security -> Icons.Outlined.Security
            SelfImprovement -> Icons.Outlined.SelfImprovement
            Sell -> Icons.Outlined.Sell
            SentimentDissatisfied -> Icons.Outlined.SentimentDissatisfied
            SentimentNeutral -> Icons.Outlined.SentimentNeutral
            SentimentSatisfied -> Icons.Outlined.SentimentSatisfied
            SentimentVeryDissatisfied -> Icons.Outlined.SentimentVeryDissatisfied
            SentimentVerySatisfied -> Icons.Outlined.SentimentVerySatisfied
            Settings -> Icons.Outlined.Settings
            SettingsSuggest -> Icons.Outlined.SettingsSuggest
            SevereCold -> Icons.Outlined.SevereCold
            Share -> Icons.Outlined.Share
            Shield -> Icons.Outlined.Shield
            ShoppingBag -> Icons.Outlined.ShoppingBag
            ShoppingBasket -> Icons.Outlined.ShoppingBasket
            ShoppingCart -> Icons.Outlined.ShoppingCart
            ShoppingCartCheckout -> Icons.Outlined.ShoppingCartCheckout
            ShowChart -> Icons.AutoMirrored.Outlined.ShowChart
            Shower -> Icons.Outlined.Shower
            Shuffle -> Icons.Outlined.Shuffle
            Sick -> Icons.Outlined.Sick
            SignLanguage -> Icons.Outlined.SignLanguage
            SingleBed -> Icons.Outlined.SingleBed
            Skateboarding -> Icons.Outlined.Skateboarding
            Smartphone -> Icons.Outlined.Smartphone
            Sms -> Icons.Outlined.Sms
            Snooze -> Icons.Outlined.Snooze
            Snowboarding -> Icons.Outlined.Snowboarding
            SolarPower -> Icons.Outlined.SolarPower
            SoupKitchen -> Icons.Outlined.SoupKitchen
            Spa -> Icons.Outlined.Spa
            Speaker -> Icons.Outlined.Speaker
            Sports -> Icons.Outlined.Sports
            SportsBar -> Icons.Outlined.SportsBar
            SportsBaseball -> Icons.Outlined.SportsBaseball
            SportsBasketball -> Icons.Outlined.SportsBasketball
            SportsCricket -> Icons.Outlined.SportsCricket
            SportsEsports -> Icons.Outlined.SportsEsports
            SportsFootball -> Icons.Outlined.SportsFootball
            SportsGolf -> Icons.Outlined.SportsGolf
            SportsHandball -> Icons.Outlined.SportsHandball
            SportsHockey -> Icons.Outlined.SportsHockey
            SportsMartialArts -> Icons.Outlined.SportsMartialArts
            SportsMma -> Icons.Outlined.SportsMma
            SportsMotorsports -> Icons.Outlined.SportsMotorsports
            SportsRugby -> Icons.Outlined.SportsRugby
            SportsSoccer -> Icons.Outlined.SportsSoccer
            SportsTennis -> Icons.Outlined.SportsTennis
            SportsVolleyball -> Icons.Outlined.SportsVolleyball
            StackedBarChart -> Icons.Outlined.StackedBarChart
            Stadium -> Icons.Outlined.Stadium
            Star -> Icons.Outlined.Star
            StarBorder -> Icons.Outlined.StarBorder
            Storage -> Icons.Outlined.Storage
            Store -> Icons.Outlined.Store
            Storefront -> Icons.Outlined.Storefront
            Subscriptions -> Icons.Outlined.Subscriptions
            Subway -> Icons.Outlined.Subway
            SupervisorAccount -> Icons.Outlined.SupervisorAccount
            Support -> Icons.Outlined.Support
            SupportAgent -> Icons.Outlined.SupportAgent
            Surfing -> Icons.Outlined.Surfing
            Synagogue -> Icons.Outlined.Synagogue
            Sync -> Icons.Outlined.Sync
            TableBar -> Icons.Outlined.TableBar
            TableRestaurant -> Icons.Outlined.TableRestaurant
            Tablet -> Icons.Outlined.Tablet
            TagFaces -> Icons.Outlined.TagFaces
            TakeoutDining -> Icons.Outlined.TakeoutDining
            Task -> Icons.Outlined.Task
            TaskAlt -> Icons.Outlined.TaskAlt
            TempleBuddhist -> Icons.Outlined.TempleBuddhist
            TempleHindu -> Icons.Outlined.TempleHindu
            Terminal -> Icons.Outlined.Terminal
            TheaterComedy -> Icons.Outlined.TheaterComedy
            Theaters -> Icons.Outlined.Theaters
            Thermostat -> Icons.Outlined.Thermostat
            ThumbDown -> Icons.Outlined.ThumbDown
            ThumbUp -> Icons.Outlined.ThumbUp
            ThumbsUpDown -> Icons.Outlined.ThumbsUpDown
            Thunderstorm -> Icons.Outlined.Thunderstorm
            Timeline -> Icons.Outlined.Timeline
            Timer -> Icons.Outlined.Timer
            Today -> Icons.Outlined.Today
            Tornado -> Icons.Outlined.Tornado
            Tour -> Icons.Outlined.Tour
            Toys -> Icons.Outlined.Toys
            Traffic -> Icons.Outlined.Traffic
            Train -> Icons.Outlined.Train
            Tram -> Icons.Outlined.Tram
            Translate -> Icons.Outlined.Translate
            TravelExplore -> Icons.Outlined.TravelExplore
            TrendingDown -> Icons.AutoMirrored.Outlined.TrendingDown
            TrendingUp -> Icons.AutoMirrored.Outlined.TrendingUp
            Tsunami -> Icons.Outlined.Tsunami
            Tune -> Icons.Outlined.Tune
            Tv -> Icons.Outlined.Tv
            TwoWheeler -> Icons.Outlined.TwoWheeler
            Umbrella -> Icons.Outlined.Umbrella
            Upload -> Icons.Outlined.Upload
            Vaccines -> Icons.Outlined.Vaccines
            Verified -> Icons.Outlined.Verified
            VerifiedUser -> Icons.Outlined.VerifiedUser
            VideoCall -> Icons.Outlined.VideoCall
            VideoChat -> Icons.Outlined.VideoChat
            VideoFile -> Icons.Outlined.VideoFile
            VideoLibrary -> Icons.Outlined.VideoLibrary
            VideogameAsset -> Icons.Outlined.VideogameAsset
            Villa -> Icons.Outlined.Villa
            VoiceChat -> Icons.Outlined.VoiceChat
            Voicemail -> Icons.Outlined.Voicemail
            Volcano -> Icons.Outlined.Volcano
            VolunteerActivism -> Icons.Outlined.VolunteerActivism
            VpnKey -> Icons.Outlined.VpnKey
            Wallet -> Icons.Outlined.Wallet
            Wallpaper -> Icons.Outlined.Wallpaper
            Warning -> Icons.Outlined.Warning
            WarningAmber -> Icons.Outlined.WarningAmber
            Watch -> Icons.Outlined.Watch
            WatchLater -> Icons.Outlined.WatchLater
            Water -> Icons.Outlined.Water
            WaterDrop -> Icons.Outlined.WaterDrop
            WaterfallChart -> Icons.Outlined.WaterfallChart
            Waves -> Icons.Outlined.Waves
            WbCloudy -> Icons.Outlined.WbCloudy
            WbSunny -> Icons.Outlined.WbSunny
            Whatshot -> Icons.Outlined.Whatshot
            Wifi -> Icons.Outlined.Wifi
            WindPower -> Icons.Outlined.WindPower
            WineBar -> Icons.Outlined.WineBar
            Woman -> Icons.Outlined.Woman
            WorkOutline -> Icons.Outlined.WorkOutline
            Yard -> Icons.Outlined.Yard
        }
}

/** Preference key for one folder of one account; folder ids repeat across accounts. */
internal fun folderIconKey(accountId: Long, folderId: Int): String = "$accountId:$folderId"

/**
 * The stored icons of [accountId] out of raw preference entries. Entries of other
 * accounts, unknown icon names, and non-custom folder ids (`0` is All chats, `-1` the
 * archive) never resolve to an icon, so those folders keep the default.
 */
internal fun parseFolderIcons(entries: Map<String, *>, accountId: Long): Map<Int, FolderIcon> =
    buildMap {
        val prefix = "$accountId:"
        for ((key, value) in entries) {
            if (!key.startsWith(prefix)) continue
            val folderId = key.removePrefix(prefix).toIntOrNull() ?: continue
            if (folderId <= 0) continue
            val icon = FolderIcon.entries.firstOrNull { it.name == value } ?: continue
            put(folderId, icon)
        }
    }

/**
 * Per-folder icon chosen by the user on this device, stored per account because folder
 * ids are only unique inside one account. Only custom folders (id above zero) can carry
 * one; All chats and the archive keep their fixed icons.
 */
object FolderIconSettings {
    private var preferences: SharedPreferences? = null
    private val mutableRevision = MutableStateFlow(0)

    /** Bumped on every change so the folder tabs re-read [iconsFor]. */
    val revision: StateFlow<Int> = mutableRevision.asStateFlow()

    fun install(context: Context) {
        if (preferences == null) {
            preferences = context.applicationContext
                .getSharedPreferences("folder_icons", Context.MODE_PRIVATE)
            mutableRevision.update { it + 1 }
        }
    }

    fun iconsFor(accountId: Long): Map<Int, FolderIcon> =
        preferences?.let { parseFolderIcons(it.all, accountId) } ?: emptyMap()

    fun iconFor(accountId: Long, folderId: Int): FolderIcon =
        if (folderId <= 0) {
            FolderIcon.Forum
        } else {
            FolderIcon.entries.firstOrNull {
                it.name == preferences?.getString(folderIconKey(accountId, folderId), null)
            } ?: FolderIcon.Forum
        }

    fun setIcon(accountId: Long, folderId: Int, icon: FolderIcon) {
        if (folderId <= 0 || iconFor(accountId, folderId) == icon) return
        val editor = preferences?.edit() ?: return
        // The default is stored as no entry, so a folder reset to it stays default
        // even if the default icon ever changes.
        if (icon == FolderIcon.Forum) {
            editor.remove(folderIconKey(accountId, folderId))
        } else {
            editor.putString(folderIconKey(accountId, folderId), icon.name)
        }
        editor.apply()
        mutableRevision.update { it + 1 }
    }
}
