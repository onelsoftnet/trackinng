package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.AlertType
import com.example.data.model.Circle
import com.example.data.model.CircleAlert
import com.example.data.model.CircleMember
import com.example.data.model.CircleMessage
import com.example.data.model.DrivingStatus
import com.example.data.model.EmergencyContact
import com.example.data.model.MessageType
import com.example.data.model.NetworkStatus
import com.example.data.model.PlaceCategory
import com.example.data.model.SavedPlace
import com.example.data.model.SharingPermissionMode
import com.example.data.model.TripRecord
import com.example.data.model.UserNotification
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class KinCircleRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  private fun <T> Flow<T>.logFirestoreErrors(
    uid: String,
    operationType: OperationType,
    path: String,
  ): Flow<T> = catch { error ->
    val firestoreError = generateSequence(error) { it.cause }
      .filterIsInstance<FirebaseFirestoreException>()
      .firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    val exceptionToLog = firestoreError ?: (error as? Exception)
    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
      handleFirestoreError(exceptionToLog, operationType, path)
    }
    throw error
  }

  // region User Profile & Privacy Settings
  fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Refusing cross-user profile observation" }
    val path = "users/$uid"
    emitAll(
      db.collection("users").document(uid)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          } else null
        }
        .logFirestoreErrors(uid, OperationType.GET, path)
    )
  }

  suspend fun ensureUserProfile(
    displayName: String,
    email: String?,
    photoUrl: String?,
  ): Result<UserProfile> {
    val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
    val docRef = db.collection("users").document(uid)
    return try {
      val existing = docRef.get().await()
      if (existing.exists()) {
        val profile = existing.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          ?: UserProfile(userId = uid, displayName = displayName.ifBlank { "Member" })
        return Result.success(profile)
      }
      val safeName = displayName.trim().ifBlank { "Family Member" }.take(60)
      val payload = mapOf(
        "userId" to uid,
        "displayName" to safeName,
        "email" to email?.take(120),
        "photoUrl" to photoUrl?.take(1000),
        "sharingEnabled" to false,
        "drivingDetectionEnabled" to false,
        "crashDetectionEnabled" to false,
        "shareBatteryAndNetwork" to false,
        "historyRetentionHours" to 168L,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null } as Map<String, Any>
      docRef.set(payload).await()
      val created = docRef.get().await()
        .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ?: UserProfile(userId = uid, displayName = safeName)
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun updateUserProfile(
    displayName: String? = null,
    phone: String? = null,
    photoUrl: String? = null,
    sharingEnabled: Boolean? = null,
    drivingDetectionEnabled: Boolean? = null,
    crashDetectionEnabled: Boolean? = null,
    shareBatteryAndNetwork: Boolean? = null,
    historyRetentionHours: Long? = null,
    activeCircleId: String? = null,
  ): Result<Unit> {
    var path = "users/unknown"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid)
      path = docRef.path
      val updates = mutableMapOf<String, Any>(
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (displayName != null) updates["displayName"] = displayName.trim().ifBlank { "Member" }.take(60)
      if (phone != null) updates["phone"] = phone.trim().take(30)
      if (photoUrl != null) updates["photoUrl"] = photoUrl.take(1000)
      if (sharingEnabled != null) updates["sharingEnabled"] = sharingEnabled
      if (drivingDetectionEnabled != null) updates["drivingDetectionEnabled"] = drivingDetectionEnabled
      if (crashDetectionEnabled != null) updates["crashDetectionEnabled"] = crashDetectionEnabled
      if (shareBatteryAndNetwork != null) updates["shareBatteryAndNetwork"] = shareBatteryAndNetwork
      if (historyRetentionHours != null) updates["historyRetentionHours"] = historyRetentionHours.coerceIn(1L, 720L)
      if (activeCircleId != null) updates["activeCircleId"] = activeCircleId.take(128)
      docRef.update(updates).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }
  // endregion

  // region Emergency Contacts & Personal Notifications
  fun observeEmergencyContacts(userId: String): Flow<List<EmergencyContact>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "users/$uid/emergency_contacts"
    emitAll(
      db.collection("users").document(uid).collection("emergency_contacts")
        .snapshots()
        .map { snap -> snap.toObjects(EmergencyContact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun addEmergencyContact(
    name: String,
    phone: String,
    relationship: String,
    notifyOnSos: Boolean = true,
  ): Result<Unit> {
    var path = "users/unknown/emergency_contacts"
    return try {
      val uid = requireUserId()
      val cleanName = name.trim().take(60)
      val cleanPhone = phone.trim().take(30)
      val cleanRel = relationship.trim().ifBlank { "Family" }.take(40)
      require(cleanName.isNotEmpty()) { "Contact name is required" }
      require(cleanPhone.length >= 3) { "Valid phone number is required" }

      val docRef = db.collection("users").document(uid).collection("emergency_contacts").document()
      path = docRef.path
      docRef.set(
        mapOf(
          "userId" to uid,
          "name" to cleanName,
          "phone" to cleanPhone,
          "relationship" to cleanRel,
          "notifyOnSos" to notifyOnSos,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteEmergencyContact(contactId: String): Result<Unit> {
    var path = "users/unknown/emergency_contacts/$contactId"
    return try {
      val uid = requireUserId()
      require(contactId.isNotBlank())
      val docRef = db.collection("users").document(uid).collection("emergency_contacts").document(contactId)
      path = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  fun observeUserNotifications(userId: String): Flow<List<UserNotification>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "users/$uid/notifications"
    emitAll(
      db.collection("users").document(uid).collection("notifications")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(50)
        .snapshots()
        .map { snap -> snap.toObjects(UserNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun addUserNotification(
    type: String,
    title: String,
    body: String,
    circleId: String? = null,
  ): Result<Unit> {
    var path = "users/unknown/notifications"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid).collection("notifications").document()
      path = docRef.path
      val payload = mapOf(
        "userId" to uid,
        "circleId" to circleId?.take(128),
        "type" to type,
        "title" to title.trim().ifBlank { "KinCircle Update" }.take(100),
        "body" to body.trim().ifBlank { "Safety notification" }.take(300),
        "readFlag" to false,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null } as Map<String, Any>
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun markNotificationRead(notificationId: String): Result<Unit> {
    var path = "users/unknown/notifications/$notificationId"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid).collection("notifications").document(notificationId)
      path = docRef.path
      docRef.update(mapOf("readFlag" to true, "updatedAt" to FieldValue.serverTimestamp())).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }
  // endregion

  // region Circles & Invites
  fun observeCircles(userId: String): Flow<List<Circle>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "circles"
    emitAll(
      db.collection("circles")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap -> snap.toObjects(Circle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  private fun generateInviteCode(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    return (1..6).map { chars.random() }.joinToString("")
  }

  suspend fun createCircle(
    name: String,
    description: String,
    userProfile: UserProfile,
    initialSharingEnabled: Boolean,
  ): Result<Circle> {
    var path = "circles"
    return try {
      val uid = requireUserId()
      val cleanName = name.trim().take(50)
      require(cleanName.length >= 2) { "Circle name must be at least 2 characters" }
      val cleanDesc = description.trim().take(160)
      val inviteCode = generateInviteCode()
      val circleRef = db.collection("circles").document()
      path = circleRef.path

      val circlePayload = mapOf(
        "name" to cleanName,
        "description" to cleanDesc,
        "ownerId" to uid,
        "inviteCode" to inviteCode,
        "lastJoinCode" to "",
        "memberUids" to listOf(uid),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      circleRef.set(circlePayload).await()

      val inviteRef = db.collection("circle_invites").document(inviteCode)
      inviteRef.set(
        mapOf(
          "circleId" to circleRef.id,
          "circleName" to cleanName,
          "createdBy" to uid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      val memberRef = circleRef.collection("members").document(uid)
      val memberPayload = buildInitialMemberPayload(
        uid = uid,
        circleId = circleRef.id,
        memberUids = listOf(uid),
        userProfile = userProfile,
        role = "OWNER",
        sharingEnabled = initialSharingEnabled,
      )
      memberRef.set(memberPayload).await()

      db.collection("users").document(uid).update(
        mapOf("activeCircleId" to circleRef.id, "updatedAt" to FieldValue.serverTimestamp())
      ).await()

      val created = circleRef.get().await()
        .toObject(Circle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ?: Circle(id = circleRef.id, name = cleanName, ownerId = uid, inviteCode = inviteCode, memberUids = listOf(uid))
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun joinCircleByCode(
    rawCode: String,
    userProfile: UserProfile,
    initialSharingEnabled: Boolean,
  ): Result<Circle> {
    val cleanCode = rawCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
    if (cleanCode.length < 6) {
      return Result.failure(IllegalArgumentException("Enter a valid 6-character invite code"))
    }
    var path = "circle_invites/$cleanCode"
    return try {
      val uid = requireUserId()
      val inviteSnap = db.collection("circle_invites").document(cleanCode).get().await()
      if (!inviteSnap.exists()) {
        return Result.failure(IllegalArgumentException("No Circle found with code $cleanCode"))
      }
      val circleId = inviteSnap.getString("circleId")
        ?: return Result.failure(IllegalStateException("Invalid invite record"))
      val circleRef = db.collection("circles").document(circleId)
      path = circleRef.path

      // Try updating membership; if already a member, reading circle directly succeeds
      val existingCircleSnap = try {
        circleRef.get().await()
      } catch (_: Exception) {
        null
      }

      val alreadyMember = existingCircleSnap?.exists() == true &&
        (existingCircleSnap.get("memberUids") as? List<*>)?.contains(uid) == true

      if (!alreadyMember) {
        circleRef.update(
          mapOf(
            "memberUids" to FieldValue.arrayUnion(uid),
            "lastJoinCode" to cleanCode,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }

      val updatedCircle = circleRef.get().await()
        .toObject(Circle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ?: return Result.failure(IllegalStateException("Circle unavailable"))

      val memberRef = circleRef.collection("members").document(uid)
      val existingMember = try {
        memberRef.get().await().exists()
      } catch (_: Exception) {
        false
      }
      if (!existingMember) {
        memberRef.set(
          buildInitialMemberPayload(
            uid = uid,
            circleId = circleId,
            memberUids = updatedCircle.memberUids,
            userProfile = userProfile,
            role = if (updatedCircle.ownerId == uid) "OWNER" else "MEMBER",
            sharingEnabled = initialSharingEnabled,
          )
        ).await()
      }

      // Propagate updated memberUids to sibling member docs so real-time list queries include the new member
      syncMemberUidsAcrossExistingDocs(circleId, updatedCircle.memberUids)

      db.collection("users").document(uid).update(
        mapOf("activeCircleId" to circleId, "updatedAt" to FieldValue.serverTimestamp())
      ).await()

      Result.success(updatedCircle)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  private suspend fun syncMemberUidsAcrossExistingDocs(circleId: String, memberUids: List<String>) {
    if (memberUids.isEmpty()) return
    val circleRef = db.collection("circles").document(circleId)
    memberUids.forEach { memberId ->
      try {
        val mRef = circleRef.collection("members").document(memberId)
        val snap = mRef.get().await()
        if (snap.exists()) {
          mRef.update(mapOf("memberUids" to memberUids, "updatedAt" to FieldValue.serverTimestamp())).await()
        }
      } catch (_: Exception) {
        // Best-effort sync on individual member documents
      }
    }
  }

  suspend fun syncCircleSubcollectionsMemberUids(circle: Circle) {
    val uid = auth.currentUser?.uid ?: return
    if (circle.id.isBlank() || circle.memberUids.isEmpty()) return
    val circleRef = db.collection("circles").document(circle.id)
    val collections = listOf("members", "places", "trips", "messages", "alerts")
    collections.forEach { col ->
      try {
        val snap = circleRef.collection(col)
          .whereArrayContains("memberUids", uid)
          .get()
          .await()
        snap.documents.forEach { doc ->
          val current = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
          if (current.toSet() != circle.memberUids.toSet()) {
            doc.reference.update(
              mapOf("memberUids" to circle.memberUids, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
          }
        }
      } catch (_: Exception) {
        // Skip collections without updates needed
      }
    }
  }

  suspend fun regenerateInviteCode(circle: Circle): Result<String> {
    var path = "circles/${circle.id}"
    return try {
      val uid = requireUserId()
      check(circle.ownerId == uid) { "Only the Circle owner can rotate the invite code" }
      val newCode = generateInviteCode()
      if (circle.inviteCode.isNotBlank()) {
        try {
          db.collection("circle_invites").document(circle.inviteCode).delete().await()
        } catch (_: Exception) {
        }
      }
      db.collection("circle_invites").document(newCode).set(
        mapOf(
          "circleId" to circle.id,
          "circleName" to circle.name,
          "createdBy" to uid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      db.collection("circles").document(circle.id).update(
        mapOf("inviteCode" to newCode, "updatedAt" to FieldValue.serverTimestamp())
      ).await()
      Result.success(newCode)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun removeMemberFromCircle(circle: Circle, targetUid: String): Result<Unit> {
    var path = "circles/${circle.id}"
    return try {
      val uid = requireUserId()
      check(circle.ownerId == uid) { "Only the Circle owner can remove members" }
      require(targetUid != uid) { "Owner cannot remove themselves" }
      val newMembers = circle.memberUids.filter { it != targetUid }
      db.collection("circles").document(circle.id).update(
        mapOf("memberUids" to newMembers, "updatedAt" to FieldValue.serverTimestamp())
      ).await()
      db.collection("circles").document(circle.id).collection("members").document(targetUid).delete().await()
      syncCircleSubcollectionsMemberUids(circle.copy(memberUids = newMembers))
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun leaveCircle(circle: Circle): Result<Unit> {
    var path = "circles/${circle.id}"
    return try {
      val uid = requireUserId()
      require(circle.ownerId != uid) { "Circle owner must transfer or delete Circle instead of leaving" }
      val newMembers = circle.memberUids.filter { it != uid }
      db.collection("circles").document(circle.id).update(
        mapOf("memberUids" to newMembers, "updatedAt" to FieldValue.serverTimestamp())
      ).await()
      db.collection("circles").document(circle.id).collection("members").document(uid).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  private fun buildInitialMemberPayload(
    uid: String,
    circleId: String,
    memberUids: List<String>,
    userProfile: UserProfile,
    role: String,
    sharingEnabled: Boolean,
  ): Map<String, Any> {
    val mode = if (sharingEnabled) SharingPermissionMode.LIVE else SharingPermissionMode.PAUSED
    return mapOf(
      "userId" to uid,
      "circleId" to circleId,
      "memberUids" to memberUids,
      "displayName" to userProfile.displayName.trim().ifBlank { "Family Member" }.take(60),
      "photoUrl" to userProfile.photoUrl.takeIf { it.isNotBlank() }?.take(1000),
      "role" to role,
      "sharingPaused" to !sharingEnabled,
      "locationPermissionMode" to mode.name,
      "latitude" to 0.0,
      "longitude" to 0.0,
      "accuracyMeters" to 0.0,
      "speedMps" to 0.0,
      "bearingDeg" to 0.0,
      "batteryPercent" to -1L,
      "networkType" to NetworkStatus.HIDDEN.name,
      "placeLabel" to "",
      "drivingStatus" to if (sharingEnabled) DrivingStatus.STATIONARY.name else DrivingStatus.PAUSED.name,
      "sosActive" to false,
      "tempShareExpiresAtMs" to 0L,
      "lastLocationUpdatedAt" to FieldValue.serverTimestamp(),
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    ).filterValues { it != null } as Map<String, Any>
  }
  // endregion

  // region Circle Members & Live Telemetry
  fun observeCircleMembers(circleId: String, userId: String): Flow<List<CircleMember>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "circles/$circleId/members"
    emitAll(
      db.collection("circles").document(circleId).collection("members")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap -> snap.toObjects(CircleMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun updateMyMemberTelemetry(
    circle: Circle,
    displayName: String,
    photoUrl: String?,
    sharingPaused: Boolean,
    permissionMode: SharingPermissionMode,
    latitude: Double,
    longitude: Double,
    accuracyMeters: Double,
    speedMps: Double,
    bearingDeg: Double,
    batteryPercent: Long,
    networkType: NetworkStatus,
    placeLabel: String,
    drivingStatus: DrivingStatus,
    tempShareExpiresAtMs: Long,
  ): Result<Unit> {
    var path = "circles/${circle.id}/members"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("circles").document(circle.id).collection("members").document(uid)
      path = docRef.path
      val safeLat = latitude.coerceIn(-90.0, 90.0)
      val safeLng = longitude.coerceIn(-180.0, 180.0)
      val safeAcc = accuracyMeters.coerceIn(0.0, 50000.0)
      val safeSpeed = speedMps.coerceIn(0.0, 200.0)
      val safeBearing = bearingDeg.coerceIn(0.0, 360.0)
      val safeBattery = batteryPercent.coerceIn(-1L, 100L)

      val snap = docRef.get().await()
      if (!snap.exists()) {
        docRef.set(
          mapOf(
            "userId" to uid,
            "circleId" to circle.id,
            "memberUids" to circle.memberUids,
            "displayName" to displayName.trim().ifBlank { "Member" }.take(60),
            "photoUrl" to photoUrl?.takeIf { it.isNotBlank() }?.take(1000),
            "role" to if (circle.ownerId == uid) "OWNER" else "MEMBER",
            "sharingPaused" to sharingPaused,
            "locationPermissionMode" to permissionMode.name,
            "latitude" to safeLat,
            "longitude" to safeLng,
            "accuracyMeters" to safeAcc,
            "speedMps" to safeSpeed,
            "bearingDeg" to safeBearing,
            "batteryPercent" to safeBattery,
            "networkType" to networkType.name,
            "placeLabel" to placeLabel.take(60),
            "drivingStatus" to drivingStatus.name,
            "sosActive" to false,
            "tempShareExpiresAtMs" to tempShareExpiresAtMs.coerceAtLeast(0L),
            "lastLocationUpdatedAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null } as Map<String, Any>
        ).await()
      } else {
        docRef.update(
          mapOf(
            "displayName" to displayName.trim().ifBlank { "Member" }.take(60),
            "photoUrl" to photoUrl?.takeIf { it.isNotBlank() }?.take(1000),
            "memberUids" to circle.memberUids,
            "sharingPaused" to sharingPaused,
            "locationPermissionMode" to permissionMode.name,
            "latitude" to safeLat,
            "longitude" to safeLng,
            "accuracyMeters" to safeAcc,
            "speedMps" to safeSpeed,
            "bearingDeg" to safeBearing,
            "batteryPercent" to safeBattery,
            "networkType" to networkType.name,
            "placeLabel" to placeLabel.take(60),
            "drivingStatus" to drivingStatus.name,
            "tempShareExpiresAtMs" to tempShareExpiresAtMs.coerceAtLeast(0L),
            "lastLocationUpdatedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null } as Map<String, Any>
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateMyCirclePermission(
    circleId: String,
    sharingPaused: Boolean,
    mode: SharingPermissionMode,
    tempShareExpiresAtMs: Long? = null,
    sosActive: Boolean? = null,
  ): Result<Unit> {
    var path = "circles/$circleId/members"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("circles").document(circleId).collection("members").document(uid)
      path = docRef.path
      val updates = mutableMapOf<String, Any>(
        "sharingPaused" to sharingPaused,
        "locationPermissionMode" to mode.name,
        "drivingStatus" to if (sharingPaused) DrivingStatus.PAUSED.name else DrivingStatus.STATIONARY.name,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (tempShareExpiresAtMs != null) updates["tempShareExpiresAtMs"] = tempShareExpiresAtMs.coerceAtLeast(0L)
      if (sosActive != null) updates["sosActive"] = sosActive
      docRef.update(updates).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }
  // endregion

  // region Saved Places
  fun observeSavedPlaces(circleId: String, userId: String): Flow<List<SavedPlace>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "circles/$circleId/places"
    emitAll(
      db.collection("circles").document(circleId).collection("places")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap -> snap.toObjects(SavedPlace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun addSavedPlace(
    circle: Circle,
    name: String,
    category: PlaceCategory,
    address: String,
    latitude: Double,
    longitude: Double,
    radiusMeters: Long,
    notifyArrival: Boolean,
    notifyDeparture: Boolean,
    alertRecipientUids: List<String>,
  ): Result<Unit> {
    var path = "circles/${circle.id}/places"
    return try {
      val uid = requireUserId()
      val cleanName = name.trim().take(60)
      require(cleanName.isNotEmpty()) { "Place name is required" }
      val docRef = db.collection("circles").document(circle.id).collection("places").document()
      path = docRef.path
      docRef.set(
        mapOf(
          "circleId" to circle.id,
          "createdBy" to uid,
          "memberUids" to circle.memberUids,
          "name" to cleanName,
          "category" to category.name,
          "address" to address.trim().take(160),
          "latitude" to latitude.coerceIn(-90.0, 90.0),
          "longitude" to longitude.coerceIn(-180.0, 180.0),
          "radiusMeters" to radiusMeters.coerceIn(50L, 5000L),
          "notifyArrival" to notifyArrival,
          "notifyDeparture" to notifyDeparture,
          "alertRecipientUids" to alertRecipientUids.take(20),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updatePlaceNotificationSettings(
    circleId: String,
    placeId: String,
    notifyArrival: Boolean,
    notifyDeparture: Boolean,
    radiusMeters: Long,
    alertRecipientUids: List<String>,
  ): Result<Unit> {
    var path = "circles/$circleId/places/$placeId"
    return try {
      requireUserId()
      val docRef = db.collection("circles").document(circleId).collection("places").document(placeId)
      path = docRef.path
      docRef.update(
        mapOf(
          "notifyArrival" to notifyArrival,
          "notifyDeparture" to notifyDeparture,
          "radiusMeters" to radiusMeters.coerceIn(50L, 5000L),
          "alertRecipientUids" to alertRecipientUids.take(20),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteSavedPlace(circleId: String, placeId: String): Result<Unit> {
    var path = "circles/$circleId/places/$placeId"
    return try {
      requireUserId()
      val docRef = db.collection("circles").document(circleId).collection("places").document(placeId)
      path = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }
  // endregion

  // region Driving Trips
  fun observeTrips(circleId: String, userId: String): Flow<List<TripRecord>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "circles/$circleId/trips"
    emitAll(
      db.collection("circles").document(circleId).collection("trips")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(TripRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.startedAt?.seconds ?: 0L }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun startTrip(
    circle: Circle,
    driverName: String,
    startLabel: String,
    startLat: Double,
    startLng: Double,
    etaMinutes: Long,
  ): Result<String> {
    var path = "circles/${circle.id}/trips"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("circles").document(circle.id).collection("trips").document()
      path = docRef.path
      val safeLat = startLat.coerceIn(-90.0, 90.0)
      val safeLng = startLng.coerceIn(-180.0, 180.0)
      val encoded = "%.5f,%.5f".format(java.util.Locale.US, safeLat, safeLng)
      docRef.set(
        mapOf(
          "circleId" to circle.id,
          "userId" to uid,
          "driverName" to driverName.trim().ifBlank { "Driver" }.take(60),
          "memberUids" to circle.memberUids,
          "status" to "ACTIVE",
          "startLabel" to startLabel.ifBlank { "Current Location" }.take(100),
          "endLabel" to "In Transit",
          "startLat" to safeLat,
          "startLng" to safeLng,
          "endLat" to safeLat,
          "endLng" to safeLng,
          "routePointsEncoded" to encoded,
          "distanceMeters" to 0.0,
          "durationSeconds" to 0L,
          "avgSpeedKmh" to 0.0,
          "maxSpeedKmh" to 0.0,
          "etaMinutes" to etaMinutes.coerceIn(0L, 10000L),
          "safetyNote" to "Active trip tracking enabled by user",
          "startedAt" to FieldValue.serverTimestamp(),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateOrCompleteTrip(
    circleId: String,
    tripId: String,
    complete: Boolean,
    endLabel: String,
    endLat: Double,
    endLng: Double,
    routePointsEncoded: String,
    distanceMeters: Double,
    durationSeconds: Long,
    avgSpeedKmh: Double,
    maxSpeedKmh: Double,
    etaMinutes: Long,
    safetyNote: String,
  ): Result<Unit> {
    var path = "circles/$circleId/trips/$tripId"
    return try {
      requireUserId()
      val docRef = db.collection("circles").document(circleId).collection("trips").document(tripId)
      path = docRef.path
      val updates = mutableMapOf<String, Any>(
        "status" to if (complete) "COMPLETED" else "ACTIVE",
        "endLabel" to endLabel.take(100),
        "endLat" to endLat.coerceIn(-90.0, 90.0),
        "endLng" to endLng.coerceIn(-180.0, 180.0),
        "routePointsEncoded" to routePointsEncoded.take(12000),
        "distanceMeters" to distanceMeters.coerceIn(0.0, 5000000.0),
        "durationSeconds" to durationSeconds.coerceIn(0L, 864000L),
        "avgSpeedKmh" to avgSpeedKmh.coerceIn(0.0, 400.0),
        "maxSpeedKmh" to maxSpeedKmh.coerceIn(0.0, 400.0),
        "etaMinutes" to if (complete) 0L else etaMinutes.coerceIn(0L, 10000L),
        "safetyNote" to safetyNote.take(160),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (complete) {
        updates["endedAt"] = FieldValue.serverTimestamp()
      }
      docRef.update(updates).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteMyLocationAndTripHistory(circles: List<Circle>): Result<Unit> {
    var path = "circles"
    return try {
      val uid = requireUserId()
      for (circle in circles) {
        path = "circles/${circle.id}/trips"
        val tripSnap = db.collection("circles").document(circle.id).collection("trips")
          .whereArrayContains("memberUids", uid)
          .get()
          .await()
        tripSnap.documents.filter { it.getString("userId") == uid }.forEach { doc ->
          doc.reference.delete().await()
        }
        // Reset member coordinates to 0,0 and pause sharing
        val memberRef = db.collection("circles").document(circle.id).collection("members").document(uid)
        val memberSnap = memberRef.get().await()
        if (memberSnap.exists()) {
          memberRef.update(
            mapOf(
              "latitude" to 0.0,
              "longitude" to 0.0,
              "speedMps" to 0.0,
              "bearingDeg" to 0.0,
              "placeLabel" to "",
              "sharingPaused" to true,
              "locationPermissionMode" to SharingPermissionMode.PAUSED.name,
              "drivingStatus" to DrivingStatus.PAUSED.name,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }
  // endregion

  // region Circle Chat & Alerts
  fun observeMessages(circleId: String, userId: String): Flow<List<CircleMessage>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "circles/$circleId/messages"
    emitAll(
      db.collection("circles").document(circleId).collection("messages")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(CircleMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun sendMessage(
    circle: Circle,
    senderName: String,
    senderPhotoUrl: String?,
    text: String,
    messageType: MessageType = MessageType.TEXT,
    sharedLat: Double? = null,
    sharedLng: Double? = null,
    sharedPlaceName: String? = null,
  ): Result<Unit> {
    var path = "circles/${circle.id}/messages"
    return try {
      val uid = requireUserId()
      val cleanText = text.trim().take(1000)
      require(cleanText.isNotEmpty()) { "Message cannot be empty" }
      val docRef = db.collection("circles").document(circle.id).collection("messages").document()
      path = docRef.path
      val payload = mapOf(
        "circleId" to circle.id,
        "senderId" to uid,
        "senderName" to senderName.trim().ifBlank { "Member" }.take(60),
        "senderPhotoUrl" to senderPhotoUrl?.takeIf { it.isNotBlank() }?.take(1000),
        "memberUids" to circle.memberUids,
        "text" to cleanText,
        "messageType" to messageType.name,
        "sharedLat" to sharedLat?.coerceIn(-90.0, 90.0),
        "sharedLng" to sharedLng?.coerceIn(-180.0, 180.0),
        "sharedPlaceName" to sharedPlaceName?.take(100),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null } as Map<String, Any>
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  fun observeCircleAlerts(circleId: String, userId: String): Flow<List<CircleAlert>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "circles/$circleId/alerts"
    emitAll(
      db.collection("circles").document(circleId).collection("alerts")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(CircleAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun postCircleAlert(
    circle: Circle,
    actorName: String,
    alertType: AlertType,
    title: String,
    message: String,
    latitude: Double,
    longitude: Double,
  ): Result<Unit> {
    var path = "circles/${circle.id}/alerts"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("circles").document(circle.id).collection("alerts").document()
      path = docRef.path
      docRef.set(
        mapOf(
          "circleId" to circle.id,
          "actorId" to uid,
          "actorName" to actorName.trim().ifBlank { "Member" }.take(60),
          "memberUids" to circle.memberUids,
          "alertType" to alertType.name,
          "title" to title.trim().ifBlank { alertType.label }.take(100),
          "message" to message.trim().ifBlank { "Circle safety update" }.take(300),
          "latitude" to latitude.coerceIn(-90.0, 90.0),
          "longitude" to longitude.coerceIn(-180.0, 180.0),
          "resolved" to false,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun resolveCircleAlert(circleId: String, alertId: String): Result<Unit> {
    var path = "circles/$circleId/alerts/$alertId"
    return try {
      requireUserId()
      val docRef = db.collection("circles").document(circleId).collection("alerts").document(alertId)
      path = docRef.path
      docRef.update(mapOf("resolved" to true, "updatedAt" to FieldValue.serverTimestamp())).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteUserAccountData(circles: List<Circle>): Result<Unit> {
    var path = "users"
    return try {
      val uid = requireUserId()
      // Remove user from any circles they belong to (delete circle if owner and sole member)
      for (circle in circles) {
        val circleRef = db.collection("circles").document(circle.id)
        if (circle.ownerId == uid && circle.memberUids.size <= 1) {
          if (circle.inviteCode.isNotBlank()) {
            try { db.collection("circle_invites").document(circle.inviteCode).delete().await() } catch (_: Exception) {}
          }
          try { circleRef.collection("members").document(uid).delete().await() } catch (_: Exception) {}
          try { circleRef.delete().await() } catch (_: Exception) {}
        } else if (circle.ownerId != uid) {
          val newMembers = circle.memberUids.filter { it != uid }
          try {
            circleRef.update(mapOf("memberUids" to newMembers, "updatedAt" to FieldValue.serverTimestamp())).await()
            circleRef.collection("members").document(uid).delete().await()
          } catch (_: Exception) {}
        }
      }
      // Delete emergency contacts & notifications
      val userRef = db.collection("users").document(uid)
      path = userRef.path
      userRef.collection("emergency_contacts").get().await().documents.forEach { it.reference.delete().await() }
      userRef.collection("notifications").get().await().documents.forEach { it.reference.delete().await() }
      userRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }
  // endregion
}
