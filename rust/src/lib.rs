//! Rust core of WA Count: keeps the unread WhatsApp count per chat, saves it,
//! and writes the summary line ("2 messages, 2 chats") the notification shows.
//! The Java side only forwards Android callbacks here (see Core.java).

use std::collections::BTreeMap;
use std::fs;
use std::path::PathBuf;
use std::sync::{Mutex, MutexGuard};

use jni::JNIEnv;
use jni::objects::{JClass, JString};
use jni::sys::{JNI_FALSE, JNI_TRUE, jboolean, jint, jstring};

const FILE: &str = "chats.txt";

/// Unread messages per chat, keyed by WhatsApp's chat id.
#[derive(Debug, Default, PartialEq)]
struct Unread {
    chats: BTreeMap<String, u32>,
}

impl Unread {
    /// Stores the unread count WhatsApp now shows for one chat.
    /// Returns true when it grew, i.e. a new message arrived and the phone should alert.
    fn set(&mut self, chat: &str, count: u32) -> bool {
        let count = count.max(1);
        let old = self.chats.insert(chat.to_owned(), count).unwrap_or(0);
        count > old
    }

    fn clear(&mut self) {
        self.chats.clear();
    }

    /// "1 message, 1 chat", "3 messages, 2 chats", or "" when nothing is unread.
    fn summary(&self) -> String {
        let chats = self.chats.len() as u32;
        if chats == 0 {
            return String::new();
        }
        let messages: u32 = self.chats.values().sum();
        format!(
            "{messages} {}, {chats} {}",
            plural(messages, "message"),
            plural(chats, "chat")
        )
    }

    fn to_text(&self) -> String {
        self.chats.iter().map(|(chat, n)| format!("{n}\t{chat}\n")).collect()
    }

    fn from_text(text: &str) -> Self {
        let chats = text
            .lines()
            .filter_map(|line| {
                let (n, chat) = line.split_once('\t')?;
                Some((chat.to_owned(), n.parse().ok()?))
            })
            .collect();
        Unread { chats }
    }
}

fn plural(n: u32, word: &str) -> String {
    if n == 1 { word.to_owned() } else { format!("{word}s") }
}

/// State shared by every Android component in the app's process.
struct Store {
    dir: Option<PathBuf>,
    unread: Unread,
}

static STORE: Mutex<Store> = Mutex::new(Store {
    dir: None,
    unread: Unread { chats: BTreeMap::new() },
});

fn store() -> MutexGuard<'static, Store> {
    STORE.lock().unwrap_or_else(|poisoned| poisoned.into_inner())
}

impl Store {
    fn save(&self) {
        if let Some(dir) = &self.dir {
            let _ = fs::write(dir.join(FILE), self.unread.to_text());
        }
    }
}

/// Core.init(String dir): loads the saved counts once per process.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_pratham_wanotify_Core_init(
    mut env: JNIEnv,
    _class: JClass,
    dir: JString,
) {
    let Ok(dir) = env.get_string(&dir) else { return };
    let dir = PathBuf::from(String::from(dir));
    let mut store = store();
    if store.dir.is_some() {
        return;
    }
    store.unread = fs::read_to_string(dir.join(FILE))
        .map(|text| Unread::from_text(&text))
        .unwrap_or_default();
    store.dir = Some(dir);
}

/// Core.onMessage(String chat, int count): true when a new message arrived.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_pratham_wanotify_Core_onMessage(
    mut env: JNIEnv,
    _class: JClass,
    chat: JString,
    count: jint,
) -> jboolean {
    let Ok(chat) = env.get_string(&chat) else { return JNI_FALSE };
    let chat = String::from(chat);
    let mut store = store();
    let grew = store.unread.set(&chat, count.max(0) as u32);
    store.save();
    if grew { JNI_TRUE } else { JNI_FALSE }
}

/// Core.summary(): the notification line, or "" when nothing is unread.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_pratham_wanotify_Core_summary(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    let text = store().unread.summary();
    env.new_string(text)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

/// Core.clear(): the user opened WhatsApp or swiped the summary away.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_pratham_wanotify_Core_clear(_env: JNIEnv, _class: JClass) {
    let mut store = store();
    store.unread.clear();
    store.save();
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn summary_counts_messages_and_chats() {
        let mut u = Unread::default();
        assert_eq!(u.summary(), "");
        assert!(u.set("a", 1));
        assert_eq!(u.summary(), "1 message, 1 chat");
        assert!(u.set("b", 1));
        assert_eq!(u.summary(), "2 messages, 2 chats");
        assert!(u.set("a", 2));
        assert_eq!(u.summary(), "3 messages, 2 chats");
    }

    #[test]
    fn repost_without_new_message_does_not_alert() {
        let mut u = Unread::default();
        u.set("a", 2);
        assert!(!u.set("a", 2));
        assert!(!u.set("a", 1));
        assert_eq!(u.summary(), "1 message, 1 chat");
    }

    #[test]
    fn zero_count_still_counts_one_message() {
        let mut u = Unread::default();
        assert!(u.set("a", 0));
        assert_eq!(u.summary(), "1 message, 1 chat");
    }

    #[test]
    fn clear_empties_everything() {
        let mut u = Unread::default();
        u.set("a", 3);
        u.clear();
        assert_eq!(u.summary(), "");
    }

    #[test]
    fn saved_text_round_trips_and_skips_bad_lines() {
        let mut u = Unread::default();
        u.set("123@s.whatsapp.net", 2);
        u.set("456-789@g.us", 1);
        assert_eq!(Unread::from_text(&u.to_text()), u);
        let junk = "x\tbad\nno tab\n3\tok\n";
        assert_eq!(Unread::from_text(junk).summary(), "3 messages, 1 chat");
    }
}
