package pl.stockmate.sync

import com.google.firebase.firestore.FirebaseFirestoreException

internal class SyncEngine(private val store: SyncStore, private val remote: WarehouseRemote) {
    suspend fun download() {
        while (true) {
            val events = remote.pull(store.sequence())
            if (events.isEmpty()) return
            store.accept(events)
            if (events.size < 100) return
        }
    }

    suspend fun run() {
        download()
        while (true) {
            val pending = store.next() ?: return
            val beforeUpload = store.sequence()
            try {
                remote.commit(decodeChange(pending.payload))
            } catch (conflict: SyncConflict) {
                download()
                store.flag(pending, conflict.message ?: "Konflikt magazynu.")
                continue
            } catch (error: FirebaseFirestoreException) {
                if (error.code !in setOf(FirebaseFirestoreException.Code.PERMISSION_DENIED, FirebaseFirestoreException.Code.ABORTED)) throw error
                download()
                if (store.sequence() == beforeUpload) throw error
                continue
            }
            download()
            check(store.next()?.eventId != pending.eventId) { "Cloud did not return the accepted operation" }
        }
    }
}
