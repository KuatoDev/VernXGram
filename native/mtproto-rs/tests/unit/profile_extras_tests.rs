use super::*;
use mono_proto::latest::api::{
    DocumentConstructor, InputStickerSet, InputStickerSetEmptyConstructor, VideoSize,
    VideoSizeConstructor, VideoSizeStickerMarkupConstructor,
};

fn sticker_document(video_thumbs: Option<Vec<VideoSize>>) -> DocumentConstructor {
    DocumentConstructor {
        flags: 0,
        id: 7,
        access_hash: 11,
        file_reference: vec![13],
        date: 20,
        mime_type: "application/x-tgsticker".into(),
        size: 128,
        thumbs: None,
        video_thumbs: video_thumbs.map(|thumbs| {
            Box::new(Vector::Vector(VectorConstructor {
                field_0: thumbs.len() as i32,
                field_1: thumbs.into_iter().map(Box::new).collect(),
            }))
        }),
        dc_id: 2,
        attributes: Box::new(Vector::Vector(VectorConstructor {
            field_0: 0,
            field_1: Vec::new(),
        })),
    }
}

fn video_size(type_: &str) -> VideoSize {
    VideoSize::VideoSize(VideoSizeConstructor {
        flags: 0,
        type_: type_.into(),
        w: 512,
        h: 512,
        size: 64,
        video_start_ts: None,
    })
}

#[test]
fn premium_sticker_is_the_video_size_type_f_document() {
    assert!(is_premium_sticker(&sticker_document(Some(vec![
        video_size("f")
    ]))));
    assert!(is_premium_sticker(&sticker_document(Some(vec![
        video_size("m"),
        video_size("f"),
    ]))));
}

#[test]
fn ordinary_sticker_documents_are_not_premium() {
    assert!(!is_premium_sticker(&sticker_document(None)));
    assert!(!is_premium_sticker(&sticker_document(Some(Vec::new()))));
    assert!(!is_premium_sticker(&sticker_document(Some(vec![
        video_size("m")
    ]))));
    assert!(!is_premium_sticker(&sticker_document(Some(vec![
        VideoSize::VideoSizeStickerMarkup(VideoSizeStickerMarkupConstructor {
            stickerset: Box::new(InputStickerSet::InputStickerSetEmpty(
                InputStickerSetEmptyConstructor {},
            )),
            sticker_id: 7,
            background_colors: Box::new(Vector::Vector(VectorConstructor {
                field_0: 0,
                field_1: Vec::new(),
            })),
        }),
    ]))));
}
