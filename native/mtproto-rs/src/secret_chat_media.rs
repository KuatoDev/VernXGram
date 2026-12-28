//! Secret-chat payload codec for every schema layer from 8 to 216 and
//! the encrypted-file helpers. Constructor ids and field shapes are
//! taken from the vendored secret-chat TL schemas
//! (`mono_proto::secret_chat::layer_*`); unit tests cross-decode this
//! manual codec against those generated types so a wrong id or field
//! order fails loudly instead of on a peer device.

use super::*;

// Constructor ids (stable across layers unless noted).
const ID_LAYER: u32 = 0x1be3_1789;
const ID_MESSAGE_BARE: u32 = 0x1f81_4f1f; // layer 8
const ID_SERVICE_BARE: u32 = 0xaa48_327d; // layer 8
const ID_MESSAGE_OLD: u32 = 0x204d_3878; // layers 17..44
const ID_MESSAGE_MID: u32 = 0x36b0_91de; // layers 45..72
const ID_MESSAGE_NEW: u32 = 0x91cc_4674; // layers 73+
const ID_SERVICE: u32 = 0x7316_4160; // layers 17+
const ID_MEDIA_EMPTY: u32 = 0x089f_5c4a;
const ID_MEDIA_PHOTO_OLD: u32 = 0x3279_8a8c; // layers ..44, no caption
const ID_MEDIA_PHOTO: u32 = 0xf1fa_8d78; // layers 45+, caption
const ID_MEDIA_VIDEO_BARE: u32 = 0x4cee_6ef3; // layer 8, no mime/caption
const ID_MEDIA_VIDEO_OLD: u32 = 0x524a_415d; // layers 17..44, mime
const ID_MEDIA_VIDEO: u32 = 0x970c_8c0e; // layers 45+, mime+caption
const ID_MEDIA_DOCUMENT_OLD: u32 = 0xb095_434b; // layers ..44, file_name
const ID_MEDIA_DOCUMENT: u32 = 0x7afe_8ae2; // layers 45..142, i32 size
const ID_MEDIA_DOCUMENT_LONG: u32 = 0x6abd_9782; // layers 143+, i64 size
const ID_MEDIA_AUDIO_BARE: u32 = 0x6080_758f; // layer 8, no mime
const ID_MEDIA_AUDIO: u32 = 0x57e0_a9cb; // layers 17+, mime
const ID_MEDIA_EXTERNAL: u32 = 0xfa95_b0dd; // layers 23+
const ID_MEDIA_GEO: u32 = 0x3548_0a59;
const ID_MEDIA_CONTACT: u32 = 0x588a_0a97;
const ID_MEDIA_VENUE: u32 = 0x8a0d_f56f; // layers 45+
const ID_MEDIA_WEBPAGE: u32 = 0xe505_11d8; // layers 45+
const ID_ATTR_IMAGE_SIZE: u32 = 0x6c37_c15c;
const ID_ATTR_ANIMATED: u32 = 0x11b5_8939;
const ID_ATTR_STICKER_OLD: u32 = 0xfb0a_5727; // layer 23, no fields
const ID_ATTR_STICKER: u32 = 0x3a55_6302; // layers 45+, alt+stickerset
const ID_ATTR_VIDEO_OLD: u32 = 0x5910_cccb; // layers ..65
const ID_ATTR_VIDEO: u32 = 0x0ef0_2ce6; // layers 66+, flags/round
const ID_ATTR_AUDIO_OLD: u32 = 0x0514_48e5; // layer 23, duration only
const ID_ATTR_AUDIO_MID: u32 = 0xded2_18e0; // layer 45, title+performer
const ID_ATTR_AUDIO: u32 = 0x9852_f9c6; // layers 46+, flags/voice
const ID_ATTR_FILENAME: u32 = 0x1559_0068;
const ID_STICKERSET_SHORT_NAME: u32 = 0x861c_c8a0;
const ID_STICKERSET_EMPTY: u32 = 0xffb6_2b95;
const ID_PHOTO_SIZE_EMPTY: u32 = 0x0e17_e23c;
const ID_PHOTO_SIZE: u32 = 0x77bf_b61b;
const ID_PHOTO_CACHED_SIZE: u32 = 0xe9a7_34fa;
const ID_FILE_LOCATION_UNAVAILABLE: u32 = 0x7c59_6b46;
const ID_FILE_LOCATION: u32 = 0x53d69076;
const ID_ACTION_SET_TTL: u32 = 0xa173_3aec;
const ID_ACTION_READ: u32 = 0x0c4f_40be;
const ID_ACTION_DELETE: u32 = 0x6561_4304;
const ID_ACTION_SCREENSHOT: u32 = 0x8ac1_f475;
const ID_ACTION_FLUSH: u32 = 0x6719_e45c;
const ID_ACTION_NOTIFY_LAYER: u32 = 0xf304_8883; // layers 17+
const ID_ACTION_RESEND: u32 = 0x5111_10b0; // layers 17+
const ID_ACTION_TYPING: u32 = 0xccb2_7641; // layers 17+
const ID_ACTION_REQUEST_KEY: u32 = 0xf3c9_611b; // layers 20+
const ID_ACTION_ACCEPT_KEY: u32 = 0x6fe1_735b;
const ID_ACTION_COMMIT_KEY: u32 = 0xec2e_0b9b;
const ID_ACTION_ABORT_KEY: u32 = 0xdd05_ec6b;
const ID_ACTION_NOOP: u32 = 0xa82f_dd63;
const ID_VECTOR: u32 = 0x1cb5_c415;
const ID_TRUE: u32 = 0x9972_75b5;

const FLAG_MEDIA: u32 = 1 << 9;
const FLAG_ENTITIES: u32 = 1 << 7;
const FLAG_VIA_BOT: u32 = 1 << 11;
const FLAG_REPLY_TO: u32 = 1 << 3;
const FLAG_GROUPED: u32 = 1 << 17;

pub(super) struct DecodedRaw {
    pub layer: i32,
    pub bare: bool,
    pub in_seq_no: i32,
    pub out_seq_no: i32,
    pub body: DecodedBody,
}

struct Writer(Vec<u8>);
impl Writer {
    fn u32(&mut self, v: u32) {
        self.0.extend_from_slice(&v.to_le_bytes());
    }
    fn i32(&mut self, v: i32) {
        self.u32(v as u32);
    }
    fn i64(&mut self, v: i64) {
        self.0.extend_from_slice(&v.to_le_bytes());
    }
    fn f64(&mut self, v: f64) {
        self.0.extend_from_slice(&v.to_le_bytes());
    }
    fn bytes(&mut self, v: &[u8]) {
        if v.len() < 254 {
            self.0.push(v.len() as u8);
        } else {
            self.0.push(254);
            self.0.extend_from_slice(&(v.len() as u32).to_le_bytes()[..3]);
        }
        self.0.extend_from_slice(v);
        while self.0.len() % 4 != 0 {
            self.0.push(0);
        }
    }
    fn string(&mut self, v: &str) {
        self.bytes(v.as_bytes());
    }
}

struct Reader<'a> {
    data: &'a [u8],
    pos: usize,
}
impl<'a> Reader<'a> {
    fn take(&mut self, n: usize) -> Result<&'a [u8], MtprotoError> {
        let end = self.pos.checked_add(n).ok_or_else(|| failed("payload_decode"))?;
        let slice = self.data.get(self.pos..end).ok_or_else(|| failed("payload_decode"))?;
        self.pos = end;
        Ok(slice)
    }
    fn u32(&mut self) -> Result<u32, MtprotoError> {
        Ok(u32::from_le_bytes(self.take(4)?.try_into().unwrap()))
    }
    fn i32(&mut self) -> Result<i32, MtprotoError> {
        Ok(self.u32()? as i32)
    }
    fn i64(&mut self) -> Result<i64, MtprotoError> {
        Ok(i64::from_le_bytes(self.take(8)?.try_into().unwrap()))
    }
    fn f64(&mut self) -> Result<f64, MtprotoError> {
        Ok(f64::from_le_bytes(self.take(8)?.try_into().unwrap()))
    }
    fn bytes(&mut self) -> Result<Vec<u8>, MtprotoError> {
        let first = self.take(1)?[0];
        let (len, header) = if first == 254 {
            let raw = self.take(3)?;
            (
                usize::from(raw[0]) | (usize::from(raw[1]) << 8) | (usize::from(raw[2]) << 16),
                4,
            )
        } else {
            (usize::from(first), 1)
        };
        let value = self.take(len)?.to_vec();
        let padded = (header + len + 3) / 4 * 4;
        self.take(padded - header - len)?;
        Ok(value)
    }
    fn string(&mut self) -> Result<String, MtprotoError> {
        String::from_utf8(self.bytes()?).map_err(|_| failed("payload_decode"))
    }
    fn finish(&self) -> Result<(), MtprotoError> {
        if self.pos == self.data.len() {
            Ok(())
        } else {
            Err(failed("payload_decode"))
        }
    }
}

fn size_i32(size: i64) -> Result<i32, MtprotoError> {
    i32::try_from(size).map_err(|_| failed("media_too_large_for_peer_layer"))
}

fn write_attributes(w: &mut Writer, layer: i32, media: &SecretMediaDto) {
    let mut attrs: Vec<Vec<u8>> = Vec::new();
    let mut push = |build: &dyn Fn(&mut Writer)| {
        let mut a = Writer(Vec::new());
        build(&mut a);
        attrs.push(a.0);
    };
    if media.width > 0 && media.height > 0 && media.kind == "document" {
        push(&|a| {
            a.u32(ID_ATTR_IMAGE_SIZE);
            a.i32(media.width);
            a.i32(media.height);
        });
    }
    if media.animated {
        push(&|a| a.u32(ID_ATTR_ANIMATED));
    }
    if media.kind == "external_document" || !media.alt.is_empty() {
        if layer < 45 {
            push(&|a| a.u32(ID_ATTR_STICKER_OLD));
        } else {
            push(&|a| {
                a.u32(ID_ATTR_STICKER);
                a.string(&media.alt);
                if media.sticker_set_short_name.is_empty() {
                    a.u32(ID_STICKERSET_EMPTY);
                } else {
                    a.u32(ID_STICKERSET_SHORT_NAME);
                    a.string(&media.sticker_set_short_name);
                }
            });
        }
    }
    if media.duration > 0 && (media.kind == "document" && media.mime_type.starts_with("video/")) {
        if layer < 66 {
            push(&|a| {
                a.u32(ID_ATTR_VIDEO_OLD);
                a.i32(media.duration);
                a.i32(media.width);
                a.i32(media.height);
            });
        } else {
            push(&|a| {
                a.u32(ID_ATTR_VIDEO);
                a.u32(if media.round_message { 1 } else { 0 });
                a.i32(media.duration);
                a.i32(media.width);
                a.i32(media.height);
            });
        }
    }
    if media.voice || media.duration > 0 && media.kind == "document"
        && media.mime_type.starts_with("audio/")
    {
        if layer < 45 {
            push(&|a| {
                a.u32(ID_ATTR_AUDIO_OLD);
                a.i32(media.duration);
            });
        } else if layer == 45 {
            push(&|a| {
                a.u32(ID_ATTR_AUDIO_MID);
                a.i32(media.duration);
                a.string(&media.title);
                a.string(&media.performer);
            });
        } else {
            push(&|a| {
                a.u32(ID_ATTR_AUDIO);
                let mut flags = 0_u32;
                if media.voice {
                    flags |= 1 << 10;
                }
                if !media.title.is_empty() {
                    flags |= 1;
                }
                if !media.performer.is_empty() {
                    flags |= 1 << 1;
                }
                if !media.waveform.is_empty() {
                    flags |= 1 << 2;
                }
                a.u32(flags);
                a.i32(media.duration);
                if !media.title.is_empty() {
                    a.string(&media.title);
                }
                if !media.performer.is_empty() {
                    a.string(&media.performer);
                }
                if !media.waveform.is_empty() {
                    a.bytes(&media.waveform);
                }
            });
        }
    }
    if !media.file_name.is_empty() && media.kind == "document" {
        push(&|a| {
            a.u32(ID_ATTR_FILENAME);
            a.string(&media.file_name);
        });
    }
    w.u32(ID_VECTOR);
    w.u32(attrs.len() as u32);
    for attr in attrs {
        w.0.extend_from_slice(&attr);
    }
}

fn read_attributes(r: &mut Reader, layer: i32, media: &mut SecretMediaDto) -> Result<(), MtprotoError> {
    if r.u32()? != ID_VECTOR {
        return Err(failed("payload_decode"));
    }
    let count = r.u32()? as usize;
    if count > 64 {
        return Err(failed("payload_decode"));
    }
    for _ in 0..count {
        match r.u32()? {
            ID_ATTR_IMAGE_SIZE => {
                media.width = r.i32()?;
                media.height = r.i32()?;
            }
            ID_ATTR_ANIMATED => media.animated = true,
            ID_ATTR_STICKER_OLD => {}
            ID_ATTR_STICKER => {
                media.alt = r.string()?;
                match r.u32()? {
                    ID_STICKERSET_EMPTY => {}
                    ID_STICKERSET_SHORT_NAME => {
                        media.sticker_set_short_name = r.string()?;
                    }
                    _ => return Err(failed("payload_decode")),
                }
            }
            ID_ATTR_VIDEO_OLD => {
                media.duration = r.i32()?;
                media.width = r.i32()?;
                media.height = r.i32()?;
            }
            ID_ATTR_VIDEO => {
                let flags = r.u32()?;
                media.round_message = flags & 1 != 0;
                media.duration = r.i32()?;
                media.width = r.i32()?;
                media.height = r.i32()?;
            }
            ID_ATTR_AUDIO_OLD => media.duration = r.i32()?,
            ID_ATTR_AUDIO_MID => {
                media.duration = r.i32()?;
                media.title = r.string()?;
                media.performer = r.string()?;
            }
            ID_ATTR_AUDIO => {
                let flags = r.u32()?;
                media.voice = flags & (1 << 10) != 0;
                media.duration = r.i32()?;
                if flags & 1 != 0 {
                    media.title = r.string()?;
                }
                if flags & (1 << 1) != 0 {
                    media.performer = r.string()?;
                }
                if flags & (1 << 2) != 0 {
                    media.waveform = r.bytes()?;
                }
            }
            ID_ATTR_FILENAME => media.file_name = r.string()?,
            _ => return Err(failed("payload_decode")),
        }
    }
    let _ = layer;
    Ok(())
}

fn write_media(w: &mut Writer, layer: i32, media: &SecretMediaDto) -> Result<(), MtprotoError> {
    match media.kind.as_str() {
        "photo" => {
            w.u32(if layer < 45 { ID_MEDIA_PHOTO_OLD } else { ID_MEDIA_PHOTO });
            w.bytes(&media.thumb);
            w.i32(media.thumb_w);
            w.i32(media.thumb_h);
            w.i32(media.width);
            w.i32(media.height);
            w.i32(size_i32(media.size)?);
            w.bytes(&media.key);
            w.bytes(&media.iv);
            if layer >= 45 {
                w.string(&media.caption);
            }
        }
        "video" => {
            w.u32(match layer {
                0..=16 => ID_MEDIA_VIDEO_BARE,
                17..=44 => ID_MEDIA_VIDEO_OLD,
                _ => ID_MEDIA_VIDEO,
            });
            w.bytes(&media.thumb);
            w.i32(media.thumb_w);
            w.i32(media.thumb_h);
            w.i32(media.duration);
            if layer >= 17 {
                w.string(&media.mime_type);
            }
            w.i32(media.width);
            w.i32(media.height);
            w.i32(size_i32(media.size)?);
            w.bytes(&media.key);
            w.bytes(&media.iv);
            if layer >= 45 {
                w.string(&media.caption);
            }
        }
        "document" => {
            if layer < 45 {
                w.u32(ID_MEDIA_DOCUMENT_OLD);
                w.bytes(&media.thumb);
                w.i32(media.thumb_w);
                w.i32(media.thumb_h);
                w.string(&media.file_name);
                w.string(&media.mime_type);
                w.i32(size_i32(media.size)?);
                w.bytes(&media.key);
                w.bytes(&media.iv);
            } else {
                w.u32(if layer >= 143 {
                    ID_MEDIA_DOCUMENT_LONG
                } else {
                    ID_MEDIA_DOCUMENT
                });
                w.bytes(&media.thumb);
                w.i32(media.thumb_w);
                w.i32(media.thumb_h);
                w.string(&media.mime_type);
                if layer >= 143 {
                    w.i64(media.size);
                } else {
                    w.i32(size_i32(media.size)?);
                }
                w.bytes(&media.key);
                w.bytes(&media.iv);
                write_attributes(w, layer, media);
                w.string(&media.caption);
            }
        }
        "audio" => {
            w.u32(if layer < 17 { ID_MEDIA_AUDIO_BARE } else { ID_MEDIA_AUDIO });
            w.i32(media.duration);
            if layer >= 17 {
                w.string(&media.mime_type);
            }
            w.i32(size_i32(media.size)?);
            w.bytes(&media.key);
            w.bytes(&media.iv);
        }
        "external_document" => {
            if layer < 23 {
                return Err(failed("media_sticker_unsupported_at_peer_layer"));
            }
            w.u32(ID_MEDIA_EXTERNAL);
            w.i64(media.external_id);
            w.i64(media.external_access_hash);
            w.i32(media.external_date);
            w.string(&media.mime_type);
            w.i32(size_i32(media.size)?);
            if media.thumb.is_empty() {
                w.u32(ID_PHOTO_SIZE_EMPTY);
                w.string("");
            } else {
                w.u32(ID_PHOTO_CACHED_SIZE);
                w.string("s");
                w.u32(ID_FILE_LOCATION_UNAVAILABLE);
                w.i64(0);
                w.i32(0);
                w.i64(0);
                w.i32(media.thumb_w);
                w.i32(media.thumb_h);
                w.bytes(&media.thumb);
            }
            w.i32(media.external_dc_id);
            write_attributes(w, layer, media);
        }
        "geo" => {
            w.u32(ID_MEDIA_GEO);
            w.f64(media.lat);
            w.f64(media.long);
        }
        "contact" => {
            w.u32(ID_MEDIA_CONTACT);
            w.string(&media.phone_number);
            w.string(&media.first_name);
            w.string(&media.last_name);
            w.i32(size_i32(media.user_id)?);
        }
        "venue" => {
            if layer < 45 {
                return Err(failed("media_venue_unsupported_at_peer_layer"));
            }
            w.u32(ID_MEDIA_VENUE);
            w.f64(media.lat);
            w.f64(media.long);
            w.string(&media.venue_title);
            w.string(&media.venue_address);
            w.string(&media.venue_provider);
            w.string(&media.venue_id);
        }
        "webpage" => {
            if layer < 45 {
                return Err(failed("media_webpage_unsupported_at_peer_layer"));
            }
            w.u32(ID_MEDIA_WEBPAGE);
            w.string(&media.url);
        }
        _ => return Err(failed("media_kind_unknown")),
    }
    Ok(())
}

fn read_media(r: &mut Reader, layer: i32) -> Result<Option<SecretMediaDto>, MtprotoError> {
    let mut media = SecretMediaDto::default();
    match r.u32()? {
        ID_MEDIA_EMPTY => return Ok(None),
        ID_MEDIA_PHOTO_OLD | ID_MEDIA_PHOTO => {
            media.kind = "photo".into();
            media.thumb = r.bytes()?;
            media.thumb_w = r.i32()?;
            media.thumb_h = r.i32()?;
            media.width = r.i32()?;
            media.height = r.i32()?;
            media.size = i64::from(r.i32()?);
            media.key = r.bytes()?;
            media.iv = r.bytes()?;
            if layer >= 45 {
                media.caption = r.string()?;
            }
        }
        ID_MEDIA_VIDEO_BARE | ID_MEDIA_VIDEO_OLD | ID_MEDIA_VIDEO => {
            media.kind = "video".into();
            media.thumb = r.bytes()?;
            media.thumb_w = r.i32()?;
            media.thumb_h = r.i32()?;
            media.duration = r.i32()?;
            if layer >= 17 {
                media.mime_type = r.string()?;
            } else {
                media.mime_type = "video/mp4".into();
            }
            media.width = r.i32()?;
            media.height = r.i32()?;
            media.size = i64::from(r.i32()?);
            media.key = r.bytes()?;
            media.iv = r.bytes()?;
            if layer >= 45 {
                media.caption = r.string()?;
            }
        }
        ID_MEDIA_DOCUMENT_OLD => {
            media.kind = "document".into();
            media.thumb = r.bytes()?;
            media.thumb_w = r.i32()?;
            media.thumb_h = r.i32()?;
            media.file_name = r.string()?;
            media.mime_type = r.string()?;
            media.size = i64::from(r.i32()?);
            media.key = r.bytes()?;
            media.iv = r.bytes()?;
        }
        ID_MEDIA_DOCUMENT | ID_MEDIA_DOCUMENT_LONG => {
            media.kind = "document".into();
            media.thumb = r.bytes()?;
            media.thumb_w = r.i32()?;
            media.thumb_h = r.i32()?;
            media.mime_type = r.string()?;
            media.size = if layer >= 143 {
                r.i64()?
            } else {
                i64::from(r.i32()?)
            };
            media.key = r.bytes()?;
            media.iv = r.bytes()?;
            read_attributes(r, layer, &mut media)?;
            media.caption = r.string()?;
        }
        ID_MEDIA_AUDIO_BARE | ID_MEDIA_AUDIO => {
            media.kind = "audio".into();
            media.voice = true;
            media.duration = r.i32()?;
            if layer >= 17 {
                media.mime_type = r.string()?;
            } else {
                media.mime_type = "audio/ogg".into();
            }
            media.size = i64::from(r.i32()?);
            media.key = r.bytes()?;
            media.iv = r.bytes()?;
        }
        ID_MEDIA_EXTERNAL => {
            media.kind = "external_document".into();
            media.external_id = r.i64()?;
            media.external_access_hash = r.i64()?;
            media.external_date = r.i32()?;
            media.mime_type = r.string()?;
            media.size = i64::from(r.i32()?);
            match r.u32()? {
                ID_PHOTO_SIZE_EMPTY => {
                    r.string()?;
                }
                ID_PHOTO_SIZE => {
                    r.string()?;
                    read_file_location(r)?;
                    media.thumb_w = r.i32()?;
                    media.thumb_h = r.i32()?;
                    r.i32()?;
                }
                ID_PHOTO_CACHED_SIZE => {
                    r.string()?;
                    read_file_location(r)?;
                    media.thumb_w = r.i32()?;
                    media.thumb_h = r.i32()?;
                    media.thumb = r.bytes()?;
                }
                _ => return Err(failed("payload_decode")),
            }
            media.external_dc_id = r.i32()?;
            read_attributes(r, layer, &mut media)?;
        }
        ID_MEDIA_GEO => {
            media.kind = "geo".into();
            media.lat = r.f64()?;
            media.long = r.f64()?;
        }
        ID_MEDIA_CONTACT => {
            media.kind = "contact".into();
            media.phone_number = r.string()?;
            media.first_name = r.string()?;
            media.last_name = r.string()?;
            media.user_id = i64::from(r.i32()?);
        }
        ID_MEDIA_VENUE => {
            media.kind = "venue".into();
            media.lat = r.f64()?;
            media.long = r.f64()?;
            media.venue_title = r.string()?;
            media.venue_address = r.string()?;
            media.venue_provider = r.string()?;
            media.venue_id = r.string()?;
        }
        ID_MEDIA_WEBPAGE => {
            media.kind = "webpage".into();
            media.url = r.string()?;
        }
        _ => return Err(failed("payload_decode")),
    }
    Ok(Some(media))
}

fn read_file_location(r: &mut Reader) -> Result<(), MtprotoError> {
    match r.u32()? {
        ID_FILE_LOCATION_UNAVAILABLE => {
            r.i64()?;
            r.i32()?;
            r.i64()?;
        }
        ID_FILE_LOCATION => {
            r.i32()?;
            r.i64()?;
            r.i32()?;
            r.i64()?;
        }
        _ => return Err(failed("payload_decode")),
    }
    Ok(())
}

fn write_action(w: &mut Writer, layer: i32, action: &InternalAction) -> Result<(), MtprotoError> {
    let unsupported = || failed("service_action_unsupported_at_peer_layer");
    match action {
        InternalAction::NotifyLayer(notify) => {
            // The action exists only from layer 17; the layer-8 schema
            // has five actions and NotifyLayer is not one of them.
            if layer < 17 {
                return Err(unsupported());
            }
            w.u32(ID_ACTION_NOTIFY_LAYER);
            w.i32(*notify);
        }
        InternalAction::SetTtl(ttl) => {
            w.u32(ID_ACTION_SET_TTL);
            w.i32(*ttl);
        }
        InternalAction::Resend(start, end) => {
            if layer < 17 {
                return Err(unsupported());
            }
            w.u32(ID_ACTION_RESEND);
            w.i32(*start);
            w.i32(*end);
        }
        InternalAction::RequestKey(exchange_id, g_a) => {
            if layer < 20 {
                return Err(unsupported());
            }
            w.u32(ID_ACTION_REQUEST_KEY);
            w.i64(*exchange_id);
            w.bytes(g_a);
        }
        InternalAction::AcceptKey(exchange_id, g_b, fingerprint) => {
            if layer < 20 {
                return Err(unsupported());
            }
            w.u32(ID_ACTION_ACCEPT_KEY);
            w.i64(*exchange_id);
            w.bytes(g_b);
            w.i64(*fingerprint);
        }
        InternalAction::CommitKey(exchange_id, fingerprint) => {
            if layer < 20 {
                return Err(unsupported());
            }
            w.u32(ID_ACTION_COMMIT_KEY);
            w.i64(*exchange_id);
            w.i64(*fingerprint);
        }
        InternalAction::AbortKey(exchange_id) => {
            if layer < 20 {
                return Err(unsupported());
            }
            w.u32(ID_ACTION_ABORT_KEY);
            w.i64(*exchange_id);
        }
        InternalAction::ReadMessages(ids) => {
            w.u32(ID_ACTION_READ);
            w.u32(ID_VECTOR);
            w.u32(ids.len() as u32);
            for id in ids {
                w.i64(*id);
            }
        }
        InternalAction::DeleteMessages => {
            w.u32(ID_ACTION_DELETE);
            w.u32(ID_VECTOR);
            w.u32(0);
        }
        InternalAction::ScreenshotMessages => {
            w.u32(ID_ACTION_SCREENSHOT);
            w.u32(ID_VECTOR);
            w.u32(0);
        }
        InternalAction::FlushHistory => w.u32(ID_ACTION_FLUSH),
        InternalAction::Typing => {
            if layer < 17 {
                return Err(unsupported());
            }
            w.u32(ID_ACTION_TYPING);
        }
        InternalAction::Noop => {
            if layer < 20 {
                return Err(unsupported());
            }
            w.u32(ID_ACTION_NOOP);
        }
        InternalAction::Unsupported => return Err(failed("service_action_unsupported")),
    }
    Ok(())
}

fn read_action(r: &mut Reader) -> Result<InternalAction, MtprotoError> {
    let read_ids = |r: &mut Reader| -> Result<Vec<i64>, MtprotoError> {
        if r.u32()? != ID_VECTOR {
            return Err(failed("payload_decode"));
        }
        let count = r.u32()? as usize;
        if count > 4096 {
            return Err(failed("payload_decode"));
        }
        let mut ids = Vec::with_capacity(count);
        for _ in 0..count {
            ids.push(r.i64()?);
        }
        Ok(ids)
    };
    Ok(match r.u32()? {
        ID_ACTION_NOTIFY_LAYER => InternalAction::NotifyLayer(r.i32()?),
        ID_ACTION_SET_TTL => InternalAction::SetTtl(r.i32()?),
        ID_ACTION_RESEND => InternalAction::Resend(r.i32()?, r.i32()?),
        ID_ACTION_REQUEST_KEY => {
            let exchange_id = r.i64()?;
            InternalAction::RequestKey(exchange_id, r.bytes()?)
        }
        ID_ACTION_ACCEPT_KEY => {
            let exchange_id = r.i64()?;
            let g_b = r.bytes()?;
            InternalAction::AcceptKey(exchange_id, g_b, r.i64()?)
        }
        ID_ACTION_COMMIT_KEY => {
            let exchange_id = r.i64()?;
            InternalAction::CommitKey(exchange_id, r.i64()?)
        }
        ID_ACTION_ABORT_KEY => InternalAction::AbortKey(r.i64()?),
        ID_ACTION_READ => InternalAction::ReadMessages(read_ids(r)?),
        ID_ACTION_DELETE => {
            read_ids(r)?;
            InternalAction::DeleteMessages
        }
        ID_ACTION_SCREENSHOT => {
            read_ids(r)?;
            InternalAction::ScreenshotMessages
        }
        ID_ACTION_FLUSH => InternalAction::FlushHistory,
        ID_ACTION_TYPING => InternalAction::Typing,
        ID_ACTION_NOOP => InternalAction::Noop,
        _ => InternalAction::Unsupported,
    })
}

/// Serialize one outgoing body for the peer layer. Layers below 17 use
/// the bare layer-8 constructors (no seq wrapper, no ttl); 17..44 wrap
/// in `decryptedMessageLayer` with the old message shape (caption in
/// the message text); 45+ carry the caption inside the media.
pub(super) fn encode_body(
    peer_layer: i32,
    body: &OutgoingBody,
    in_seq_no: i32,
    out_seq_no: i32,
    random_bytes: &[u8],
) -> Result<Vec<u8>, MtprotoError> {
    if peer_layer < MIN_PEER_LAYER {
        return Err(failed("peer_layer_below_minimum"));
    }
    let layer = peer_layer.min(MY_LAYER);
    let mut inner = Writer(Vec::new());
    match body {
        OutgoingBody::Text {
            random_id,
            ttl,
            text,
            media,
        } => {
            if layer < 17 {
                inner.u32(ID_MESSAGE_BARE);
                inner.i64(*random_id);
                inner.bytes(random_bytes);
                inner.string(text);
                match media {
                    Some(media) => write_media(&mut inner, layer, media)?,
                    None => inner.u32(ID_MEDIA_EMPTY),
                }
            } else if layer < 45 {
                inner.u32(ID_MESSAGE_OLD);
                inner.i64(*random_id);
                inner.i32(*ttl);
                inner.string(text);
                match media {
                    Some(media) => write_media(&mut inner, layer, media)?,
                    None => inner.u32(ID_MEDIA_EMPTY),
                }
            } else {
                inner.u32(if layer < 73 { ID_MESSAGE_MID } else { ID_MESSAGE_NEW });
                inner.u32(if media.is_some() { FLAG_MEDIA } else { 0 });
                inner.i64(*random_id);
                inner.i32(*ttl);
                inner.string(text);
                if let Some(media) = media {
                    write_media(&mut inner, layer, media)?;
                }
            }
        }
        OutgoingBody::Service { random_id, action } => {
            if layer < 17 {
                inner.u32(ID_SERVICE_BARE);
                inner.i64(*random_id);
                inner.bytes(random_bytes);
                write_action(&mut inner, layer, action)?;
            } else {
                inner.u32(ID_SERVICE);
                inner.i64(*random_id);
                write_action(&mut inner, layer, action)?;
            }
        }
    }
    if layer < 17 {
        return Ok(inner.0);
    }
    let mut w = Writer(Vec::new());
    w.u32(ID_LAYER);
    w.bytes(random_bytes);
    w.i32(layer);
    w.i32(in_seq_no);
    w.i32(out_seq_no);
    w.0.extend_from_slice(&inner.0);
    Ok(w.0)
}

fn read_message(r: &mut Reader, layer: i32, constructor: u32) -> Result<DecodedBody, MtprotoError> {
    match constructor {
        ID_MESSAGE_BARE => {
            let random_id = r.i64()?;
            r.bytes()?;
            let text = r.string()?;
            let media = read_media(r, 8)?;
            Ok(DecodedBody::Text {
                random_id,
                ttl: 0,
                text,
                media,
            })
        }
        ID_MESSAGE_OLD => {
            let random_id = r.i64()?;
            let ttl = r.i32()?;
            let text = r.string()?;
            let media = read_media(r, layer)?;
            Ok(DecodedBody::Text {
                random_id,
                ttl,
                text,
                media,
            })
        }
        ID_MESSAGE_MID | ID_MESSAGE_NEW => {
            let flags = r.u32()?;
            if constructor == ID_MESSAGE_NEW {
                // no_webpage (bit 1) and silent (bit 5) are `true`
                // fields ahead of random_id in the layer-73+ shape.
                if flags & (1 << 1) != 0 {
                    if r.u32()? != ID_TRUE {
                        return Err(failed("payload_decode"));
                    }
                }
                if flags & (1 << 5) != 0 {
                    if r.u32()? != ID_TRUE {
                        return Err(failed("payload_decode"));
                    }
                }
            }
            let random_id = r.i64()?;
            let ttl = r.i32()?;
            let text = r.string()?;
            let media = if flags & FLAG_MEDIA != 0 {
                read_media(r, layer)?
            } else {
                None
            };
            if flags & FLAG_ENTITIES != 0 {
                // Caption formatting is not rendered in secret chats;
                // skip the entity vector field by field.
                if r.u32()? != ID_VECTOR {
                    return Err(failed("payload_decode"));
                }
                let count = r.u32()? as usize;
                if count > 4096 {
                    return Err(failed("payload_decode"));
                }
                for _ in 0..count {
                    match r.u32()? {
                        0x7392_4be0 | 0x76a6_d327 => {
                            r.i32()?;
                            r.i32()?;
                            r.string()?;
                        }
                        0xc8cf_05f8 => {
                            r.i32()?;
                            r.i32()?;
                            r.i64()?;
                        }
                        0xbb92_ba95 | 0xfa04_579d | 0x6f63_5b0d | 0x6cef_8ac7 | 0x6ed0_2538
                        | 0x64e4_75c2 | 0xbd61_0bc9 | 0x826f_8b60 | 0x28a2_0571 | 0x9c4e_7e8b
                        | 0xbf06_93d4 | 0x020d_f5d0 | 0x32ca_960f => {
                            r.i32()?;
                            r.i32()?;
                        }
                        _ => return Err(failed("payload_decode")),
                    }
                }
            }
            if flags & FLAG_VIA_BOT != 0 {
                r.string()?;
            }
            if flags & FLAG_REPLY_TO != 0 {
                r.i64()?;
            }
            if constructor == ID_MESSAGE_NEW && flags & FLAG_GROUPED != 0 {
                r.i64()?;
            }
            Ok(DecodedBody::Text {
                random_id,
                ttl,
                text,
                media,
            })
        }
        ID_SERVICE_BARE => {
            let random_id = r.i64()?;
            r.bytes()?;
            let action = read_action(r)?;
            Ok(DecodedBody::Service { random_id, action })
        }
        ID_SERVICE => {
            let random_id = r.i64()?;
            let action = read_action(r)?;
            Ok(DecodedBody::Service { random_id, action })
        }
        _ => Err(failed("payload_decode")),
    }
}

/// Parse one decrypted payload body (after the length prefix).
pub(super) fn decode_body(body: &[u8]) -> Result<DecodedRaw, MtprotoError> {
    let mut r = Reader { data: body, pos: 0 };
    let constructor = r.u32()?;
    let decoded = match constructor {
        ID_LAYER => {
            r.bytes()?;
            let layer = r.i32()?;
            if layer < MIN_PEER_LAYER {
                return Err(failed("peer_layer_below_minimum"));
            }
            let in_seq_no = r.i32()?;
            let out_seq_no = r.i32()?;
            let inner = r.u32()?;
            DecodedRaw {
                layer,
                bare: false,
                in_seq_no,
                out_seq_no,
                body: read_message(&mut r, layer, inner)?,
            }
        }
        ID_MESSAGE_BARE | ID_SERVICE_BARE => DecodedRaw {
            layer: MIN_PEER_LAYER,
            bare: true,
            in_seq_no: 0,
            out_seq_no: 0,
            body: read_message(&mut r, MIN_PEER_LAYER, constructor)?,
        },
        _ => return Err(failed("payload_decode")),
    };
    r.finish()?;
    Ok(decoded)
}

/// MTProto 1.0 message key and AES key/iv (secret chats below layer
/// 46, and the receive fallback below layer 73). `x` is 0 for the chat
/// originator, 8 for the other party.
pub(super) fn mtproto1_msg_key(plaintext_without_padding: &[u8]) -> [u8; 16] {
    sha1(plaintext_without_padding)[4..20].try_into().unwrap()
}

pub(super) fn mtproto1_aes_key_iv(
    key: &[u8],
    msg_key: &[u8; 16],
    originator: bool,
) -> ([u8; 32], [u8; 32]) {
    let x = if originator { 0 } else { 8 };
    let mut a = Vec::with_capacity(48);
    a.extend_from_slice(msg_key);
    a.extend_from_slice(&key[x..x + 32]);
    let sha1_a = sha1(&a);
    let mut b = Vec::with_capacity(48);
    b.extend_from_slice(&key[32 + x..48 + x]);
    b.extend_from_slice(msg_key);
    b.extend_from_slice(&key[48 + x..64 + x]);
    let sha1_b = sha1(&b);
    let mut c = Vec::with_capacity(48);
    c.extend_from_slice(&key[64 + x..96 + x]);
    c.extend_from_slice(msg_key);
    let sha1_c = sha1(&c);
    let mut d = Vec::with_capacity(48);
    d.extend_from_slice(msg_key);
    d.extend_from_slice(&key[96 + x..128 + x]);
    let sha1_d = sha1(&d);
    let mut aes_key = [0_u8; 32];
    aes_key[..8].copy_from_slice(&sha1_a[..8]);
    aes_key[8..20].copy_from_slice(&sha1_b[8..20]);
    aes_key[20..32].copy_from_slice(&sha1_c[4..16]);
    let mut aes_iv = [0_u8; 32];
    aes_iv[..12].copy_from_slice(&sha1_a[8..20]);
    aes_iv[12..20].copy_from_slice(&sha1_b[..8]);
    aes_iv[20..24].copy_from_slice(&sha1_c[16..20]);
    aes_iv[24..32].copy_from_slice(&sha1_d[..8]);
    (aes_key, aes_iv)
}

/// MD5 (RFC 1321), needed for the encrypted-file key fingerprint and
/// the `inputEncryptedFileUploaded` checksum. Not used for secrecy.
pub(super) fn md5(data: &[u8]) -> [u8; 16] {
    const S: [u32; 64] = [
        7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 5, 9, 14, 20, 5, 9, 14, 20, 5,
        9, 14, 20, 5, 9, 14, 20, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 6,
        10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
    ];
    const K: [u32; 64] = [
        0xd76aa478, 0xe8c7b756, 0x242070db, 0xc1bdceee, 0xf57c0faf, 0x4787c62a, 0xa8304613,
        0xfd469501, 0x698098d8, 0x8b44f7af, 0xffff5bb1, 0x895cd7be, 0x6b901122, 0xfd987193,
        0xa679438e, 0x49b40821, 0xf61e2562, 0xc040b340, 0x265e5a51, 0xe9b6c7aa, 0xd62f105d,
        0x02441453, 0xd8a1e681, 0xe7d3fbc8, 0x21e1cde6, 0xc33707d6, 0xf4d50d87, 0x455a14ed,
        0xa9e3e905, 0xfcefa3f8, 0x676f02d9, 0x8d2a4c8a, 0xfffa3942, 0x8771f681, 0x6d9d6122,
        0xfde5380c, 0xa4beea44, 0x4bdecfa9, 0xf6bb4b60, 0xbebfbc70, 0x289b7ec6, 0xeaa127fa,
        0xd4ef3085, 0x04881d05, 0xd9d4d039, 0xe6db99e5, 0x1fa27cf8, 0xc4ac5665, 0xf4292244,
        0x432aff97, 0xab9423a7, 0xfc93a039, 0x655b59c3, 0x8f0ccc92, 0xffeff47d, 0x85845dd1,
        0x6fa87e4f, 0xfe2ce6e0, 0xa3014314, 0x4e0811a1, 0xf7537e82, 0xbd3af235, 0x2ad7d2bb,
        0xeb86d391,
    ];
    let (mut a0, mut b0, mut c0, mut d0) = (0x67452301_u32, 0xefcdab89_u32, 0x98badcfe_u32, 0x10325476_u32);
    let mut message = data.to_vec();
    let bit_len = (data.len() as u64).wrapping_mul(8);
    message.push(0x80);
    while message.len() % 64 != 56 {
        message.push(0);
    }
    message.extend_from_slice(&bit_len.to_le_bytes());
    for chunk in message.chunks_exact(64) {
        let mut m = [0_u32; 16];
        for (i, word) in m.iter_mut().enumerate() {
            *word = u32::from_le_bytes(chunk[i * 4..i * 4 + 4].try_into().unwrap());
        }
        let (mut a, mut b, mut c, mut d) = (a0, b0, c0, d0);
        for i in 0..64 {
            let (f, g) = match i / 16 {
                0 => ((b & c) | (!b & d), i),
                1 => ((d & b) | (!d & c), (5 * i + 1) % 16),
                2 => (b ^ c ^ d, (3 * i + 5) % 16),
                _ => (c ^ (b | !d), (7 * i) % 16),
            };
            let sum = a
                .wrapping_add(f)
                .wrapping_add(K[i])
                .wrapping_add(m[g]);
            a = d;
            d = c;
            c = b;
            b = b.wrapping_add(sum.rotate_left(S[i]));
        }
        a0 = a0.wrapping_add(a);
        b0 = b0.wrapping_add(b);
        c0 = c0.wrapping_add(c);
        d0 = d0.wrapping_add(d);
    }
    let mut out = [0_u8; 16];
    out[..4].copy_from_slice(&a0.to_le_bytes());
    out[4..8].copy_from_slice(&b0.to_le_bytes());
    out[8..12].copy_from_slice(&c0.to_le_bytes());
    out[12..].copy_from_slice(&d0.to_le_bytes());
    out
}

/// `encryptedFile.key_fingerprint`: first 4 bytes of md5(key+iv) XOR
/// the next 4, as a little-endian i32.
pub(super) fn file_key_fingerprint(key: &[u8], iv: &[u8]) -> i32 {
    let mut joined = Vec::with_capacity(key.len() + iv.len());
    joined.extend_from_slice(key);
    joined.extend_from_slice(iv);
    let digest = md5(&joined);
    i32::from_le_bytes(digest[..4].try_into().unwrap())
        ^ i32::from_le_bytes(digest[4..8].try_into().unwrap())
}

pub(super) fn md5_hex(data: &[u8]) -> String {
    md5(data).iter().map(|b| format!("{b:02x}")).collect()
}

/// Encrypt file bytes with a fresh one-time key/iv, padded with random
/// bytes to a multiple of 16. Returns (ciphertext, key, iv).
pub(super) fn encrypt_file(plaintext: &[u8]) -> Result<(Vec<u8>, Vec<u8>, Vec<u8>), MtprotoError> {
    let mut key = vec![0_u8; 32];
    let mut iv = vec![0_u8; 32];
    fill_random(&mut key).map_err(|_| failed("random_unavailable"))?;
    fill_random(&mut iv).map_err(|_| failed("random_unavailable"))?;
    let mut padded = plaintext.to_vec();
    let padding = (16 - padded.len() % 16) % 16;
    let start = padded.len();
    padded.resize(start + padding, 0);
    if padding > 0 {
        fill_random(&mut padded[start..]).map_err(|_| failed("random_unavailable"))?;
    }
    aes_ige_encrypt_in_place(&mut padded, &key, &iv).map_err(|_| failed("aes_ige_encrypt"))?;
    Ok((padded, key, iv))
}

/// Decrypt downloaded encrypted-file bytes and truncate the random
/// padding back to the size declared inside the secret message.
pub(super) fn decrypt_file(
    ciphertext: &[u8],
    key: &[u8],
    iv: &[u8],
    size: i64,
) -> Result<Vec<u8>, MtprotoError> {
    if key.len() != 32 || iv.len() != 32 {
        return Err(failed("media_file_key_invalid"));
    }
    if size < 0 || ciphertext.len() % 16 != 0 || (size as usize) > ciphertext.len() {
        return Err(failed("media_file_size_invalid"));
    }
    let mut plain = ciphertext.to_vec();
    aes_ige_decrypt_in_place(&mut plain, key, iv).map_err(|_| failed("aes_ige_decrypt"))?;
    plain.truncate(size as usize);
    Ok(plain)
}
