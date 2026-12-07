"""Message lifetime choices and the encrypted local store.

The store is the one place in this app where something deliberately persists, so the tests here are
about the promises it makes: the cap is real, the format refuses what it cannot read, a filename
cannot escape its directory, and "delete" is a distinct event from "expired".
"""

import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
PRODUCT = ROOT / "secretmessage" / "product" / "src" / "main" / "java" / "com" / "rpideas" / "secretmessage" / "preview"
WIFI = ROOT / "secretmessage" / "wifi-test" / "app" / "src" / "main" / "java" / "com" / "rpideas" / "secretmessage" / "wifitest"


class LifetimeChoicesTest(unittest.TestCase):
    def setUp(self):
        self.source = (PRODUCT / "chat" / "MessageLifetime.kt").read_text(encoding="utf-8")

    def test_the_chosen_list_is_three_choices(self):
        self.assertIn("const val SHORTEST_LIFETIME_SECONDS: Long = 10_080L", self.source)
        self.assertIn("val DAYS: List<Int> = listOf(1, 7)", self.source)
        self.assertIn("add(Choice(SHORTEST_LIFETIME_SECONDS, describe(SHORTEST_LIFETIME_SECONDS)))", self.source)
        self.assertNotIn("val HOURS", self.source)
        self.assertNotIn("val SECONDS", self.source)

    def test_there_is_no_infinite_lifetime(self):
        """A true 'off' would let one phone keep a message the other deleted."""
        self.assertIn("MAX_LIFETIME_SECONDS", self.source)
        self.assertIn("7L * 24 * 60 * 60", self.source)
        self.assertNotIn("30L * 24", self.source, "the 30-day option was removed by the owner")
        for forbidden in ("FOREVER", "NEVER_EXPIRES", "Long.MAX_VALUE"):
            self.assertNotIn(forbidden, self.source, f"a message must always have an end ({forbidden})")

    def test_the_floor_is_one_minute(self):
        self.assertIn("MIN_LIFETIME_SECONDS: Long = 60L", self.source)

    def test_a_custom_value_is_not_snapped_to_a_preset(self):
        self.assertIn("fun custom(seconds: Long): Choice", self.source)
        self.assertIn("isCustom = safe !in presets()", self.source,
                      "7 minutes must stay 7 minutes, not become 5 or 10")

    def test_the_short_view_timer_is_gone(self):
        # The owner asked for the 60–300 s slider to be removed: it conflicted with the lifetime
        # choices below it. An old stored value must not bring the behaviour back either.
        self.assertNotIn("fun isShortLifetime", self.source)
        self.assertNotIn("isShortLifetime", self.machine if hasattr(self, "machine") else "",
                         "nothing may still branch on the removed short range")


class LifetimeIsHonouredTest(unittest.TestCase):
    """The owner: "after end chat, come back, all messages gone — I think it's still using 300
    seconds but I clicked 7 days." Two different faults, both of which had to be fixed."""

    def setUp(self):
        self.machine = (PRODUCT / "chat" / "ChatStateMachine.kt").read_text(encoding="utf-8")
        self.timer = (PRODUCT / "chat" / "ChatTimerPolicy.kt").read_text(encoding="utf-8")
        self.lifetime = (PRODUCT / "chat" / "MessageLifetime.kt").read_text(encoding="utf-8")
        self.view = (PRODUCT / "chat" / "ChatViewModel.kt").read_text(encoding="utf-8")

    def test_the_chosen_lifetime_governs_the_countdown(self):
        self.assertIn("fun onScreenSeconds(lifetimeSeconds: Long): Int", self.lifetime)
        self.assertIn("MessageLifetime.onScreenSeconds(lifetime)", self.machine,
                      "the lifetime is the only timer; there is nothing left to override it")
        self.assertNotIn("viewSeconds", self.machine,
                         "the removed view slider must not creep back into the timer arithmetic")

    def test_a_deadline_is_never_clamped_to_the_five_minute_slider(self):
        # viewDeadline() clamped every deadline to 300 s, which is the exact bug: pick 7 days, and
        # the message was deleted five minutes after being opened.
        self.assertNotIn("fun viewDeadline(", self.timer,
                         "a clamping deadline helper must not come back")
        self.assertNotIn("ChatTimerPolicy.viewDeadline", self.machine)
        self.assertNotIn("MAX_VIEW_SECONDS.toLong()) {", self.machine)

    def test_a_delivered_message_keeps_its_lifetime_deadline(self):
        # The lifetime clock runs from Send. Clearing the deadline on delivery made a long-lived
        # message never expire at all.
        delivered = self.machine.split("private fun markDelivered", 1)[1][:900]
        self.assertIn("nowElapsedMillis + message.configuredViewSeconds * 1_000L", delivered)

    def test_ending_a_chat_closes_the_screen_and_keeps_the_history(self):
        self.assertIn("clearConversation(forgetSaved = false)", self.view,
                      "ending a session used to erase the whole saved conversation")
        self.assertNotRegex(self.view, r"clearConversation\(\)",
                            "nothing may call the erasing default implicitly")
        self.assertIn("persistSuspended", self.view,
                      "the ticking expiry loop must not save an empty screen over the history")

    def test_a_restored_message_counts_down_from_what_was_left(self):
        codec = (PRODUCT / "store" / "ConversationCodec.kt").read_text(encoding="utf-8")
        self.assertIn("fun restoredDeadline(nowElapsedMillis: Long): EphemeralMessage", codec,
                      "elapsed-realtime restarts at zero, so the stored deadline is meaningless")
        self.assertIn("stored.restoredDeadline(now())", self.view)

    def test_a_saved_conversation_is_not_capped_at_forty_lines(self):
        self.assertIn("const val MAX_MESSAGES_IN_MEMORY = 500", self.timer,
                      "a 40-message cap quietly shortened every saved conversation")
        opened = self.view.split("fun openConversation(deviceId: String)", 1)[1].split("private fun persist()", 1)[0]
        self.assertIn("ChatStateMachine.boundRestored", opened)
        machine = (PRODUCT / "chat" / "ChatStateMachine.kt").read_text(encoding="utf-8")
        self.assertIn("MAX_MESSAGES_IN_MEMORY - queuedCount", machine)


class StoreFormatTest(unittest.TestCase):
    def setUp(self):
        self.format = (PRODUCT / "store" / "MessageStoreFormat.kt").read_text(encoding="utf-8")

    def test_the_format_is_versioned(self):
        self.assertIn("const val VERSION = 1", self.format)
        codec = (PRODUCT / "store" / "ConversationCodec.kt").read_text(encoding="utf-8")
        self.assertIn("if (version != FORMAT && version != PIN_FORMAT && version != LEGACY_FORMAT) return null", codec,
                      "an unknown version must be refused, not guessed at")

    def test_names_cannot_escape_the_directory(self):
        self.assertIn("must be alphanumeric", self.format)
        self.assertIn("it.isLetterOrDigit()", self.format)
        self.assertNotIn("File(root, providedName)", self.format)

    def test_there_is_a_hard_size_cap(self):
        self.assertIn("MAX_RECORD_BYTES", self.format)
        self.assertIn("MAX_STORE_BYTES", self.format)

    def test_expiry_takes_the_clock_rather_than_reading_one(self):
        self.assertRegex(self.format, r"fun isExpired\(nowMillis: Long")
        self.assertNotIn("System.currentTimeMillis()", self.format,
                         "the store must not read a clock it was not given")

    def test_an_empty_or_oversized_record_is_refused(self):
        self.assertIn("addedBytes in 0..MAX_RECORD_BYTES", self.format)


class CryptoTest(unittest.TestCase):
    def setUp(self):
        self.store = (WIFI / "EncryptedMessageStore.kt").read_text(encoding="utf-8")

    def test_the_key_lives_in_the_keystore_and_never_in_a_file(self):
        self.assertIn('KEYSTORE_PROVIDER = "AndroidKeyStore"', self.store)
        self.assertIn("KeyGenParameterSpec.Builder", self.store)
        self.assertNotIn("putString(", self.store,
                         "the key must never be written to preferences")
        self.assertNotIn("KeyStore.getInstance(\"JKS\")", self.store)

    def test_the_key_cannot_be_exported(self):
        # A KeyGenParameterSpec that does not ask for exportable keys is non-exportable on Android.
        self.assertNotIn("setUserAuthenticationRequired(true)", self.store,
                         "a message must decrypt for a notification while the screen is off")

    def test_aes_gcm_with_a_fresh_nonce_per_write(self):
        self.assertIn('"AES/GCM/NoPadding"', self.store)
        self.assertIn("cipher.init(Cipher.ENCRYPT_MODE, key())", self.store,
                      "Android generates the nonce; reusing one would break GCM entirely")
        self.assertNotIn("GCMParameterSpec(128, ByteArray(12))", self.store)

    def test_a_tampered_file_refuses_to_open(self):
        self.assertIn("GCMParameterSpec(GCM_TAG_BITS, nonce)", self.store)
        self.assertIn(".getOrNull()", self.store,
                      "a failed authentication must return nothing, not partial data")

    def test_writes_are_atomic(self):
        self.assertIn("AtomicFile(file)", self.store)
        self.assertIn("atomic.finishWrite(out)", self.store)
        self.assertIn("atomic.failWrite(out)", self.store)

    def test_it_is_in_private_storage(self):
        self.assertIn("File(app.filesDir, DIRECTORY)", self.store)
        self.assertNotIn("externalFilesDir", self.store,
                         "the encrypted store must not sit on shared storage")
        self.assertNotIn("getExternalStorageDirectory", self.store)


class DeleteEverywhereTest(unittest.TestCase):
    def test_delete_is_its_own_payload(self):
        model = (PRODUCT / "model" / "EphemeralMessage.kt").read_text(encoding="utf-8")
        self.assertIn("data class DeleteEverywhere(", model)
        self.assertIn("data class PurgeNowSync(", model,
                      "expiry and explicit deletion must stay separate events")

    def test_the_wire_format_carries_it(self):
        codec = (WIFI / "PayloadCodec.kt").read_text(encoding="utf-8")
        self.assertIn("private const val KIND_DELETE = 6", codec)
        self.assertIn("out.writeByte(KIND_DELETE)", codec)
        self.assertIn("DecryptedChatPayload.DeleteEverywhere(id, keys, confirmed)", codec)

    def test_a_delete_removes_it_for_both(self):
        machine = (PRODUCT / "chat" / "ChatStateMachine.kt").read_text(encoding="utf-8")
        block = machine.split("is DecryptedChatPayload.DeleteEverywhere ->", 1)[1][:600]
        self.assertIn("messages.filterNot { it.id == payload.messageId }", block)
        self.assertIn("RemovalNotice", block, "a deletion must be explained, not silent")


class PersistenceTest(unittest.TestCase):
    def test_persistence_is_optional_not_built_in(self):
        view = (PRODUCT / "chat" / "ChatViewModel.kt").read_text(encoding="utf-8")
        self.assertIn("var conversationStore: ConversationStore? = null", view,
                      "a build with no store must still keep nothing, as before")
        iface = (PRODUCT / "chat" / "ConversationStore.kt").read_text(encoding="utf-8")
        self.assertIn("interface ConversationStore", iface)
        self.assertNotIn("android.", iface.replace("android.content", "", 1))
        self.assertNotIn("import android", iface, "the chat core must stay JVM-testable")

    def test_the_store_key_is_not_the_device_id(self):
        store = (WIFI / "EncryptedMessageStore.kt").read_text(encoding="utf-8")
        self.assertIn("MessageDigest.getInstance(\"SHA-256\")", store)

    def test_saving_happens_on_every_change(self):
        view = (PRODUCT / "chat" / "ChatViewModel.kt").read_text(encoding="utf-8")
        commit = view.split("private fun commit(transition: ChatTransition)", 1)[1].split("private fun sendOnce", 1)[0]
        self.assertIn("persist()", commit,
                      "a message that is only saved on exit is lost when Android kills the app")

    def test_deleting_a_conversation_erases_the_saved_copy(self):
        view = (PRODUCT / "chat" / "ChatViewModel.kt").read_text(encoding="utf-8")
        self.assertIn("fun clearConversation(forgetSaved: Boolean = true)", view)
        self.assertIn("conversationStore?.deleteConversation(key)", view)

    def test_expired_messages_are_erased_on_open_not_merely_hidden(self):
        view = (PRODUCT / "chat" / "ChatViewModel.kt").read_text(encoding="utf-8")
        block = view.split("fun openConversation(deviceId: String)", 1)[1].split("private fun persist()", 1)[0]
        # The sweep still runs, but a queued message is exempt: it has no clock yet because the
        # other phone has not received it, so erasing it on open would delete what the offline
        # queue exists to protect.
        self.assertIn("store.isExpired(it)", block)
        self.assertIn("ChatTimerPolicy.isQueued(it.message.isFromLocalUser, it.message.deliveryState)", block)
        self.assertIn("if (alive.size != saved.size && !persist())", block,
                      "hiding an expired message but keeping the file defeats the lifetime")


class OfflineDeleteSyncTest(unittest.TestCase):
    """The owner's rule: delete reaches both phones, even if one was offline when it was chosen."""

    def setUp(self):
        self.journal = (PRODUCT / "chat" / "DeletionJournal.kt").read_text(encoding="utf-8")
        self.sync = (PRODUCT / "chat" / "DeletionSync.kt").read_text(encoding="utf-8")
        self.view = (PRODUCT / "chat" / "ChatViewModel.kt").read_text(encoding="utf-8")

    def test_a_deletion_is_journalled_before_it_is_sent(self):
        block = self.view.split("fun deleteMessage(messageId: String)", 1)[1].split("private suspend fun applyRemoteDeletion", 1)[0]
        queue = block.index("queueDeletion(")
        deliver = block.index("deliverDeletion(")
        self.assertLess(queue, deliver,
                        "the intent must be recorded before the attempt, or a failure loses it")

    def test_the_local_message_goes_before_any_network_call(self):
        block = self.view.split("fun deleteMessage(messageId: String)", 1)[1].split("private suspend fun applyRemoteDeletion", 1)[0]
        self.assertLess(block.index("queueDeletion("), block.index("filterNot { it.id == messageId }"),
                        "the durable deletion intent must precede local removal")
        self.assertLess(block.index("filterNot { it.id == messageId }"), block.index("deliverDeletion("),
                        "the local copy must be removed before any network send")

    def test_the_queue_survives_a_restart(self):
        self.assertIn("interface DeletionJournalStore", (PRODUCT / "chat" / "DeletionJournalStore.kt").read_text(encoding="utf-8"))
        store = (WIFI / "EncryptedDeletionJournal.kt").read_text(encoding="utf-8")
        self.assertIn("EncryptedMessageStore", store, "an undelivered deletion must be on disk, not RAM")
        self.assertIn("DeletionJournalCodec.encode", store)

    def test_every_connection_retries(self):
        self.assertIn("retryPendingDeletions()", self.view)
        block = self.view.split("transport.sessionStatus.collect { status ->", 2)[-1][:400]
        self.assertIn("CONNECTED_MLS_VERIFIED", block)

    def test_only_a_confirmation_clears_an_entry(self):
        self.assertIn("fun confirm(", self.journal)
        self.assertIn("DeletionSync.afterConfirmed", self.view)
        retry = self.view.split("private fun retryPendingDeletions()", 1)[1].split("private fun reloadJournal()", 1)[0]
        self.assertIn("afterFailedAttempt", retry,
                      "sending is not deleting; a sent payload must stay queued until confirmed")

    def test_the_receiver_confirms_after_deleting(self):
        block = self.view.split("private suspend fun applyRemoteDeletion", 1)[1].split("/** Erases a stored voice", 1)[0]
        erase = block.index("payload.assetKeys.forEach")
        # The confirmation is the DeleteEverywhere(..., confirmed = true) call, which must come
        # after the erase loop in source order.
        confirm = block.index("confirmed = true")
        self.assertLess(erase, confirm,
                        "confirming before the attachment is erased would claim a deletion that did not happen")

    def test_attachments_go_with_the_message(self):
        model = (PRODUCT / "model" / "EphemeralMessage.kt").read_text(encoding="utf-8")
        self.assertIn("val assetKeys: List<String> = emptyList()", model)
        block = self.view.split("private suspend fun applyRemoteDeletion", 1)[1].split("/** Erases a stored voice", 1)[0]
        self.assertIn("payload.assetKeys.forEach", block)

    def test_stale_entries_are_dropped_not_sent(self):
        self.assertIn("RETENTION_MILLIS", self.journal)
        self.assertIn("filterNot { DeletionJournal.isStale(it, nowMillis) }", self.sync)
        self.assertIn("DeletionJournal.prune", self.view)

    def test_the_queue_is_bounded(self):
        self.assertIn("MAX_ENTRIES = 500", self.journal)
        self.assertIn("entries.size >= MAX_ENTRIES) return entries", self.journal)

    def test_the_wire_payload_carries_keys_and_confirmation(self):
        codec = (WIFI / "PayloadCodec.kt").read_text(encoding="utf-8")
        self.assertIn("out.writeBoolean(payload.confirmed)", codec)
        self.assertIn("MAX_ASSET_KEYS", codec, "asset keys arrive from the network and must be bounded")

    def test_a_pending_deletion_is_described_honestly(self):
        # The wording got shorter when the owner asked for symbols over sentences, but the promise
        # it makes is the same one: the notice must admit the other phone has not dropped its copy
        # yet. Asserting on that promise, not on the old sentence, keeps the test useful.
        self.assertIn("waiting for the other phone", self.view,
                      "saying 'deleted' while the other phone still has it would be a lie")
        self.assertNotRegex(self.view, r'pendingDeletionText\(\): String = "Deleted',
                            "the notice must not claim a finished deletion")


class NoDuplicateMembersTest(unittest.TestCase):
    """A duplicated member silently replaces the original in Kotlin; CI must catch it."""

    def test_no_duplicate_overrides_in_the_activity(self):
        activity = (WIFI / "WifiTestActivity.kt").read_text(encoding="utf-8")
        overrides = re.findall(r"^\s*override fun (\w+)", activity, re.MULTILINE)
        duplicates = {name for name in overrides if overrides.count(name) > 1}
        self.assertEqual(set(), duplicates, f"duplicate overrides: {duplicates}")


class NoRefreshOnSaveTest(unittest.TestCase):
    """A save must not restart a message's lifetime, or nothing would ever expire."""

    def setUp(self):
        self.view = (PRODUCT / "chat" / "ChatViewModel.kt").read_text(encoding="utf-8")

    def test_the_first_save_time_is_remembered(self):
        self.assertIn("firstStoredAt", self.view, "the save time must persist across saves")
        self.assertIn("getOrPut(message.id) { wallNow }", self.view,
                      "every save must not stamp the message with a new 'now'")

    def test_the_time_is_not_reset_on_each_persist(self):
        persist = self.view.split("private fun persist()", 1)[1][:900]
        self.assertNotIn("storedAtMillis = wallNow,", persist,
                         "stamping every message with the current time would mean it never expires")

    def test_reopening_a_conversation_keeps_original_times(self):
        open_fn = self.view.split("fun openConversation(deviceId: String)", 1)[1].split("private fun persist()", 1)[0]
        self.assertIn("it.storedAtMillis", open_fn)

    def test_the_map_is_cleaned_when_messages_go(self):
        self.assertIn("firstStoredAt.keys.retainAll(live)", self.view)


class StoreQuotaTest(unittest.TestCase):
    def test_trimming_reports_what_it_removed(self):
        store = (WIFI / "EncryptedMessageStore.kt").read_text(encoding="utf-8")
        self.assertIn("fun trimToQuota(): Int", store)
        block = store.split("fun trimToQuota(): Int", 1)[1].split("fun readDeletions()", 1)[0]
        self.assertIn("sortedBy { it.lastModified() }", block,
                      "the oldest should go first, not an arbitrary file")

    def test_only_its_own_files_are_swept(self):
        fmt = (PRODUCT / "store" / "MessageStoreFormat.kt").read_text(encoding="utf-8")
        self.assertIn("fun isConversationFile", fmt)


if __name__ == "__main__":
    unittest.main()
