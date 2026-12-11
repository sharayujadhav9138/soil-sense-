package com.example.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.R
import com.example.auth.isFirebaseConfigured
import com.example.data.SoilSenseRepository
import com.example.data.local.OfflineFirstRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class FirestoreSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!isFirebaseConfigured(applicationContext)) return Result.success()
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: return Result.success()
        val databaseId = applicationContext.getString(R.string.firestore_database_id)
        val cloudRepo = SoilSenseRepository(FirebaseFirestore.getInstance(databaseId))
        val offlineFirst = OfflineFirstRepository(applicationContext, cloudRepo)
        offlineFirst.flushPendingSync(uid)
        return Result.success()
    }
}
