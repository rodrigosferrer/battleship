package com.battleship.online

import android.os.SystemClock
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener

/** El modo en línea sobre el SDK de Firebase para Android. */
fun firebaseBackend(database: FirebaseDatabase, auth: FirebaseAuth): OnlineBackend =
    OnlineBackend(FirebaseOnlineDatabase(database), { auth.currentUser?.uid }, AndroidClock)

private object AndroidClock : GameClock {
    override fun now(): Long = System.currentTimeMillis()
    override fun elapsed(): Long = SystemClock.elapsedRealtime()
}

private class FirebaseOnlineDatabase(private val database: FirebaseDatabase) : OnlineDatabase {
    override fun update(values: Map<String, Any?>, done: (DatabaseFailure?) -> Unit) {
        database.reference.updateChildren(values) { error, _ -> done(error?.toFailure()) }
    }

    override fun set(path: String, value: Any?, done: (DatabaseFailure?) -> Unit) {
        database.getReference(path).setValue(value) { error, _ -> done(error?.toFailure()) }
    }

    override fun push(path: String, value: Any?) {
        database.getReference(path).push().setValue(value)
    }

    override fun watch(path: String, onCancelled: (DatabaseFailure) -> Unit, onChange: (DataNode) -> Unit): AutoCloseable {
        val ref = database.getReference(path)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) = onChange(snapshot.toNode())
            override fun onCancelled(error: DatabaseError) = onCancelled(error.toFailure())
        }
        ref.addValueEventListener(listener)
        return AutoCloseable { ref.removeEventListener(listener) }
    }

    override fun watchChildren(path: String, onAdded: (DataNode) -> Unit): AutoCloseable {
        val query = database.getReference(path).orderByKey()
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) = onAdded(snapshot.toNode())
            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }
        query.addChildEventListener(listener)
        return AutoCloseable { query.removeEventListener(listener) }
    }

    override fun removeOnDisconnect(path: String) {
        database.getReference(path).onDisconnect().removeValue()
    }

    override fun cancelOnDisconnect(path: String) {
        database.getReference(path).onDisconnect().cancel()
    }

    override fun goOnline() = database.goOnline()
    override fun goOffline() = database.goOffline()
}

private fun DatabaseError.toFailure() = DatabaseFailure(message, code == DatabaseError.PERMISSION_DENIED)

private fun DataSnapshot.toNode() = DataNode(key, plainValue())

/** El valor con todos sus hijos en mapas: `getValue()` cambia por listas los mapas con claves 0, 1, 2… */
private fun DataSnapshot.plainValue(): Any? = if (hasChildren()) children.associate { it.key to it.plainValue() } else value
