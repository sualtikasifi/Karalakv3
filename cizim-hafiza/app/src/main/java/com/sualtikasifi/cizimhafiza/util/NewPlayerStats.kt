package com.sualtikasifi.cizimhafiza.util

import com.google.firebase.Timestamp
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.Date

/** Reads the `newPlayers` markers (reviewer only, see firestore.rules): counts for a stretch of time, the total, the languages. */
class NewPlayerStats(private val firestore: FirebaseFirestore) {
    private val markers get() = firestore.collection(NewPlayers.COLLECTION)

    /** Players first seen in [fromMillis, toMillis): one aggregate read per thousand of them. */
    suspend fun count(fromMillis: Long, toMillis: Long): Long =
        markers.whereGreaterThanOrEqualTo("at", Timestamp(Date(fromMillis)))
            .whereLessThan("at", Timestamp(Date(toMillis)))
            .count().get(AggregateSource.SERVER).await().count

    suspend fun total(): Long = markers.count().get(AggregateSource.SERVER).await().count

    /** Language of each player first seen since [fromMillis] (at most 1,000), counted. */
    suspend fun languages(fromMillis: Long): Map<String, Int> =
        markers.whereGreaterThanOrEqualTo("at", Timestamp(Date(fromMillis))).limit(1_000).get().await().documents
            .groupingBy { (it.getString("lang") ?: "?").take(8) }.eachCount()
}
