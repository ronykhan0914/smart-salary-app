package com.ronykhan.taqwa.feature

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * নির্ভুল অবস্থানের একমাত্র shared engine (সব GPS পথ এখান দিয়ে যায়):
 *
 * - প্রাথমিক: FusedLocationProvider (PRIORITY_HIGH_ACCURACY)।
 * - Play services না থাকলে/চালু ব্যর্থ হলে: LocationManager (GPS + Network)।
 * - একটিমাত্র পাঠ নয়: কমপক্ষে ৮ সেকেন্ড, সর্বোচ্চ ৩০ সেকেন্ড ধরে একাধিক
 *   পাঠ নিয়ে [PreciseLocationScoring] দিয়ে সেরাটা বাছাই হয় (outlier,
 *   mock ও নির্ভুলতা-হীন পাঠ বাদ; বয়সের শাস্তিসহ score)।
 * - last-known অবস্থান কখনো ফলাফল নয়, শুধু অগ্রগতির ইঙ্গিত।
 * - listener/callback সব পথে finally-তে বন্ধ হয় (leak নেই)।
 * - ব্যর্থতার প্রতিটি কারণে আলাদা বাংলা বার্তা ও করণীয়।
 * - শুধু coarse (Approximate) অনুমতিতে কোনো fix স্থায়ী হয় না।
 */

enum class LocationPurpose { GENERAL, MOSQUE }

/** একটি GPS পাঠ (Android Location থেকে নেওয়া বিশুদ্ধ রূপ; test হয়)। */
data class PreciseFix(
    val latitude: Double,
    val longitude: Double,
    /** ±মিটার; null = নির্ভুলতা অজানা (gate-এ আটকাবে)। */
    val accuracyMeters: Float?,
    /** fix-এর নিজের সময় (Location.time) — সংরক্ষণে এটাই gpsTimestamp। */
    val timeMs: Long,
    val elapsedRealtimeNanos: Long,
    val provider: String?,
    val isMock: Boolean
)

enum class GateVerdict { GOOD, WARNING, REJECTED_INACCURATE, REJECTED_UNKNOWN }

enum class PreciseFailureKind {
    NO_PERMISSION, COARSE_ONLY, LOCATION_OFF, TIMEOUT,
    INACCURATE, UNKNOWN_ACCURACY, MOCK_ONLY, UNAVAILABLE
}

sealed interface PreciseLocationResult {
    data class Success(
        val fix: PreciseFix,
        val verdict: GateVerdict,
        val readingCount: Int,
        val source: String,
        /** WARNING হলে সতর্কবার্তা, নইলে null। */
        val warningMessage: String?
    ) : PreciseLocationResult

    data class Failure(
        val kind: PreciseFailureKind,
        val message: String
    ) : PreciseLocationResult
}

/**
 * বিশুদ্ধ scoring/gate হিসাব — Android ছাড়াই unit test হয়।
 *
 * Gate: সাধারণ কাজে ≤৫০মি ভালো, ৫০–১০০মি সতর্কতাসহ গ্রহণ, >১০০মি
 * স্থায়ী নয়। মসজিদের স্থানাঙ্কে ≤৩০মি বাধ্যতামূলক। নির্ভুলতা অজানা
 * হলে সবসময় বাতিল।
 */
object PreciseLocationScoring {
    const val GOOD_MAX_METERS = 50f
    const val WARNING_MAX_METERS = 100f
    const val MOSQUE_MAX_METERS = 30f
    /** মসজিদ service-এর পাঠ গ্রহণের সর্বোচ্চ নির্ভুলতা-ব্যাসার্ধ। */
    const val SERVICE_MAX_METERS = 50f
    /** এর চেয়ে পুরোনো পাঠ বাছাইয়ে ঢোকে না (cached/stale বাদ)। */
    const val MAX_AGE_SECONDS = 45.0
    /** প্রতি সেকেন্ড বয়সে score-এ যোগ হওয়া শাস্তি (মিটার-সমতুল্য)। */
    const val AGE_PENALTY_PER_SECOND = 2.0

    fun ageSeconds(fix: PreciseFix, nowMs: Long, nowElapsedNanos: Long): Double {
        if (fix.elapsedRealtimeNanos > 0 && nowElapsedNanos >= fix.elapsedRealtimeNanos) {
            return (nowElapsedNanos - fix.elapsedRealtimeNanos) / 1_000_000_000.0
        }
        return ((nowMs - fix.timeMs) / 1000.0).coerceAtLeast(0.0)
    }

    /** বাছাইয়ে ঢোকার যোগ্যতা: mock নয়, নির্ভুলতা জানা, স্থানাঙ্ক বৈধ, তাজা। */
    fun isUsable(fix: PreciseFix, nowMs: Long, nowElapsedNanos: Long): Boolean {
        val acc = fix.accuracyMeters ?: return false
        if (fix.isMock) return false
        if (!acc.isFinite() || acc <= 0f) return false
        if (!fix.latitude.isFinite() || !fix.longitude.isFinite()) return false
        if (abs(fix.latitude) > 90.0 || abs(fix.longitude) > 180.0) return false
        if (fix.latitude == 0.0 && fix.longitude == 0.0) return false
        return ageSeconds(fix, nowMs, nowElapsedNanos) <= MAX_AGE_SECONDS
    }

    /** কম score = ভালো: নির্ভুলতা + বয়সের শাস্তি। */
    fun score(fix: PreciseFix, nowMs: Long, nowElapsedNanos: Long): Double {
        val acc = fix.accuracyMeters?.toDouble() ?: Double.MAX_VALUE
        val age = ageSeconds(fix, nowMs, nowElapsedNanos)
        return acc + minOf(age, 30.0) * AGE_PENALTY_PER_SECOND
    }

    /**
     * একাধিক পাঠ থেকে সেরা: আগে অযোগ্য বাদ, তারপর median কেন্দ্র থেকে
     * দূরের outlier বাদ (কমপক্ষে ৩টি পাঠ থাকলে), শেষে সর্বনিম্ন score।
     */
    fun selectBest(
        candidates: List<PreciseFix>,
        nowMs: Long,
        nowElapsedNanos: Long
    ): PreciseFix? {
        val usable = candidates.filter { isUsable(it, nowMs, nowElapsedNanos) }
        if (usable.isEmpty()) return null
        val pool = if (usable.size >= 3) {
            val centerLat = median(usable.map { it.latitude })
            val centerLon = median(usable.map { it.longitude })
            val medianAcc = median(usable.map { it.accuracyMeters!!.toDouble() })
            val threshold = maxOf(120.0, medianAcc * 4.0)
            val inliers = usable.filter {
                distanceMeters(it.latitude, it.longitude, centerLat, centerLon) <= threshold
            }
            if (inliers.isNotEmpty()) inliers else usable
        } else {
            usable
        }
        return pool.minByOrNull { score(it, nowMs, nowElapsedNanos) }
    }

    fun gate(accuracyMeters: Float?, purpose: LocationPurpose): GateVerdict {
        val acc = accuracyMeters
        if (acc == null || !acc.isFinite() || acc <= 0f) {
            return GateVerdict.REJECTED_UNKNOWN
        }
        return when (purpose) {
            LocationPurpose.MOSQUE ->
                if (acc <= MOSQUE_MAX_METERS) GateVerdict.GOOD
                else GateVerdict.REJECTED_INACCURATE
            LocationPurpose.GENERAL -> when {
                acc <= GOOD_MAX_METERS -> GateVerdict.GOOD
                acc <= WARNING_MAX_METERS -> GateVerdict.WARNING
                else -> GateVerdict.REJECTED_INACCURATE
            }
        }
    }

    /**
     * মসজিদ জিওফেন্স সিদ্ধান্ত (accuracy gate + hysteresis):
     * - mock/অজানা/>[SERVICE_MAX_METERS] নির্ভুলতায় সিদ্ধান্ত নেই (null),
     *   আগের অবস্থাই থাকে — ভুল প্রবেশ/বাহির রেকর্ড হয় না।
     * - প্রবেশ: দূরত্ব ≤ radius। বাহির: দূরত্ব > radius + max(২০মি,
     *   নির্ভুলতা)। মাঝের ব্যান্ডে আগের অবস্থা (কাঁপুনি/দ্বৈত রেকর্ড নয়)।
     */
    fun mosqueInside(
        distanceMeters: Double,
        radiusMeters: Int,
        accuracyMeters: Float?,
        isMock: Boolean,
        wasInside: Boolean
    ): Boolean? {
        val acc = accuracyMeters ?: return null
        if (isMock || !acc.isFinite() || acc <= 0f || acc > SERVICE_MAX_METERS) return null
        if (!distanceMeters.isFinite() || distanceMeters < 0) return null
        val radius = radiusMeters.coerceIn(30, 1000).toDouble()
        return when {
            distanceMeters <= radius -> true
            distanceMeters > radius + maxOf(20.0, acc.toDouble()) -> false
            else -> wasInside
        }
    }

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earth = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * earth * asin(sqrt(a).coerceAtMost(1.0))
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid]
        else (sorted[mid - 1] + sorted[mid]) / 2.0
    }
}

object PreciseLocation {
    private const val MIN_WINDOW_MS = 8_000L
    private const val MAX_WINDOW_MS = 30_000L
    private const val WARNING_ACCEPT_MS = 20_000L

    private val BN_DIGITS = "০১২৩৪৫৬৭৮৯"
    private fun bn(value: Int): String =
        value.toString().map { if (it in '0'..'9') BN_DIGITS[it - '0'] else it }
            .joinToString("")

    /** ±মিটার বাংলা অঙ্কে; অজানা হলে "অজানা"। */
    fun accuracyText(accuracyMeters: Float?): String =
        if (accuracyMeters == null || !accuracyMeters.isFinite()) "±অজানা মিটার"
        else "±${bn(accuracyMeters.roundToInt())} মিটার"

    /**
     * একবারের নির্ভুল অবস্থান। [onProgress]-এ live অগ্রগতি (সেরা ±মিটারসহ)
     * যায়; শেষ ফলাফল Success/Failure — ব্যর্থতায় কিছুই সংরক্ষণ হয় না,
     * সংরক্ষণের দায়িত্ব caller-এর (gate পেরোনো Success পেলেই)।
     */
    suspend fun request(
        context: Context,
        purpose: LocationPurpose = LocationPurpose.GENERAL,
        onProgress: (String) -> Unit = {}
    ): PreciseLocationResult {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            return PreciseLocationResult.Failure(
                PreciseFailureKind.NO_PERMISSION,
                "অবস্থানের অনুমতি দেওয়া হয়নি, তাই GPS চলবে না। করণীয়: আবার " +
                    "চেষ্টা করে Precise (নির্ভুল) অবস্থানের অনুমতি দিন, অথবা " +
                    "তালিকা থেকে এলাকা বেছে নিন।"
            )
        }
        if (!fine) {
            // Coarse-only: আনুমানিক অবস্থান কখনো gpsVerified হবে না।
            return PreciseLocationResult.Failure(
                PreciseFailureKind.COARSE_ONLY,
                "শুধু আনুমানিক (Approximate) অবস্থানের অনুমতি দেওয়া আছে, তাই " +
                    "নির্ভুল GPS অবস্থান স্থায়ী করা হয়নি। করণীয়: ফোনের " +
                    "সেটিংসে তাকওয়া অ্যাপের Location অনুমতিতে Precise বেছে " +
                    "নিন, তারপর আবার চেষ্টা করুন।"
            )
        }
        val manager = context.getSystemService(Context.LOCATION_SERVICE)
            as? LocationManager
            ?: return PreciseLocationResult.Failure(
                PreciseFailureKind.UNAVAILABLE,
                "এই ফোনে অবস্থান সেবা পাওয়া যায়নি। করণীয়: তালিকা থেকে " +
                    "এলাকা বেছে নিন।"
            )
        if (!isLocationEnabled(manager)) {
            return PreciseLocationResult.Failure(
                PreciseFailureKind.LOCATION_OFF,
                "ফোনের GPS বন্ধ আছে (Location বন্ধ)। করণীয়: অবস্থান " +
                    "সেটিংস থেকে Location চালু করে খোলা জায়গায় আবার " +
                    "চেষ্টা করুন, অথবা তালিকা থেকে এলাকা বেছে নিন।"
            )
        }

        // last-known শুধু ইঙ্গিত — ফলাফল হিসেবে কখনো নয়।
        lastKnownHint(manager)?.let { hint ->
            onProgress(
                "শেষ জানা অবস্থান ${accuracyText(hint.accuracyMeters)} " +
                    "(ইঙ্গিত মাত্র)। নতুন নির্ভুল পাঠ নেওয়া হচ্ছে…"
            )
        } ?: onProgress("GPS দিয়ে নির্ভুল অবস্থান খোঁজা হচ্ছে…")

        val useFused = isPlayServicesAvailable(context)
        var outcome = collect(context, purpose, useFused, onProgress)
        if (useFused && outcome.startError != null && outcome.readings.isEmpty()) {
            // Fused চালুই হয়নি — LocationManager fallback।
            onProgress("GPS-এর বিকল্প পথে অবস্থান খোঁজা হচ্ছে…")
            outcome = collect(context, purpose, useFused = false, onProgress)
        }
        return evaluate(outcome, purpose)
    }

    private fun evaluate(
        outcome: CollectOutcome,
        purpose: LocationPurpose
    ): PreciseLocationResult {
        val nowMs = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtimeNanos()
        val best = PreciseLocationScoring.selectBest(outcome.readings, nowMs, nowElapsed)
        if (best == null) {
            return when {
                outcome.providersOff -> PreciseLocationResult.Failure(
                    PreciseFailureKind.LOCATION_OFF,
                    "পাঠ নেওয়ার মাঝে ফোনের GPS বন্ধ হয়ে গেছে। করণীয়: " +
                        "Location চালু করে খোলা জায়গায় আবার চেষ্টা করুন।"
                )
                outcome.readings.isNotEmpty() &&
                    outcome.readings.all { it.isMock } ->
                    PreciseLocationResult.Failure(
                        PreciseFailureKind.MOCK_ONLY,
                        "শুধু ভুয়া (mock) অবস্থানের পাঠ পাওয়া গেছে, তাই তা " +
                            "গ্রহণ করা হয়নি। করণীয়: mock location অ্যাপ বন্ধ " +
                            "করে আসল GPS দিয়ে আবার চেষ্টা করুন।"
                    )
                outcome.readings.any { it.accuracyMeters == null } ->
                    PreciseLocationResult.Failure(
                        PreciseFailureKind.UNKNOWN_ACCURACY,
                        "GPS পাঠ পাওয়া গেলেও তার নির্ভুলতা (±মিটার) জানা " +
                            "যায়নি, তাই অবস্থান স্থায়ী করা হয়নি। করণীয়: " +
                            "খোলা জায়গায় আবার চেষ্টা করুন; বারবার হলে ফোনের " +
                            "Location সেটিংসে Wi-Fi/Bluetooth scanning চালু করুন।"
                    )
                outcome.startError == PreciseFailureKind.NO_PERMISSION ->
                    PreciseLocationResult.Failure(
                        PreciseFailureKind.NO_PERMISSION,
                        "অবস্থানের অনুমতি পাওয়া যায়নি, তাই GPS চলবে না। " +
                            "করণীয়: Precise (নির্ভুল) অবস্থানের অনুমতি দিয়ে " +
                            "আবার চেষ্টা করুন।"
                    )
                outcome.startError != null -> PreciseLocationResult.Failure(
                    PreciseFailureKind.UNAVAILABLE,
                    "এই ফোনে অবস্থান সেবা চালু করা যায়নি। করণীয়: ফোন " +
                        "আবার চালু করে চেষ্টা করুন, অথবা তালিকা থেকে এলাকা " +
                        "বেছে নিন।"
                )
                else -> PreciseLocationResult.Failure(
                    PreciseFailureKind.TIMEOUT,
                    "নির্ধারিত সময়ে GPS পাঠ পাওয়া যায়নি। করণীয়: ঘরের " +
                        "ভেতরে থাকলে জানালার কাছে বা খোলা জায়গায় গিয়ে " +
                        "আবার চেষ্টা করুন।"
                )
            }
        }
        val verdict = PreciseLocationScoring.gate(best.accuracyMeters, purpose)
        val limit = if (purpose == LocationPurpose.MOSQUE)
            PreciseLocationScoring.MOSQUE_MAX_METERS
        else PreciseLocationScoring.WARNING_MAX_METERS
        return when (verdict) {
            GateVerdict.REJECTED_UNKNOWN -> PreciseLocationResult.Failure(
                PreciseFailureKind.UNKNOWN_ACCURACY,
                "GPS পাঠের নির্ভুলতা (±মিটার) জানা যায়নি, তাই অবস্থান " +
                    "স্থায়ী করা হয়নি। করণীয়: খোলা জায়গায় আবার চেষ্টা করুন।"
            )
            GateVerdict.REJECTED_INACCURATE -> PreciseLocationResult.Failure(
                PreciseFailureKind.INACCURATE,
                "GPS নির্ভুলতা এখন ${accuracyText(best.accuracyMeters)}, যা " +
                    "প্রয়োজনীয় সীমার (±${bn(limit.roundToInt())} মিটার) বাইরে, " +
                    "তাই অবস্থান স্থায়ী করা হয়নি। করণীয়: খোলা আকাশের নিচে " +
                    "কিছুক্ষণ অপেক্ষা করে আবার চেষ্টা করুন।"
            )
            GateVerdict.GOOD, GateVerdict.WARNING -> PreciseLocationResult.Success(
                fix = best,
                verdict = verdict,
                readingCount = outcome.readings.size,
                source = outcome.source,
                warningMessage = if (verdict == GateVerdict.WARNING)
                    "সতর্কতা: নির্ভুলতা ${accuracyText(best.accuracyMeters)} " +
                        "(±৫০ মিটারের বেশি)। নামাজের সময়ে সামান্য পার্থক্য হতে " +
                        "পারে; খোলা জায়গায় আবার GPS নিলে আরও নির্ভুল হবে।"
                else null
            )
        }
    }

    // ------------------------------------------------------------ সংগ্রহ

    private sealed interface CollectEvent {
        data class Fix(val fix: PreciseFix) : CollectEvent
        data class StartFailed(val kind: PreciseFailureKind) : CollectEvent
        data object ProvidersOff : CollectEvent
    }

    private data class CollectOutcome(
        val readings: List<PreciseFix>,
        val source: String,
        val startError: PreciseFailureKind? = null,
        val providersOff: Boolean = false
    )

    private suspend fun collect(
        context: Context,
        purpose: LocationPurpose,
        useFused: Boolean,
        onProgress: (String) -> Unit
    ): CollectOutcome {
        val channel = Channel<CollectEvent>(Channel.UNLIMITED)
        var stopper: () -> Unit = {}
        val readings = mutableListOf<PreciseFix>()
        var startError: PreciseFailureKind? = null
        var providersOff = false
        var reportedMock = false
        var reportedUnknown = false
        try {
            stopper = try {
                if (useFused) startFused(context, 1_000L, 0f) { fix ->
                    channel.trySend(CollectEvent.Fix(fix))
                } { kind -> channel.trySend(CollectEvent.StartFailed(kind)) }
                else startLocationManager(context, 1_000L, 0f,
                    onFix = { fix -> channel.trySend(CollectEvent.Fix(fix)) },
                    onProvidersOff = { channel.trySend(CollectEvent.ProvidersOff) })
            } catch (e: SecurityException) {
                return CollectOutcome(
                    readings, sourceName(useFused),
                    startError = PreciseFailureKind.NO_PERMISSION
                )
            } catch (e: Exception) {
                return CollectOutcome(
                    readings, sourceName(useFused),
                    startError = PreciseFailureKind.UNAVAILABLE
                )
            }

            val startedAt = SystemClock.elapsedRealtime()
            while (true) {
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                if (shouldStop(elapsed, readings, purpose)) break
                val event = withTimeoutOrNull(500L) { channel.receive() }
                    ?: continue
                when (event) {
                    is CollectEvent.Fix -> {
                        readings.add(event.fix)
                        val nowMs = System.currentTimeMillis()
                        val nowElapsed = SystemClock.elapsedRealtimeNanos()
                        val best = PreciseLocationScoring.selectBest(
                            readings, nowMs, nowElapsed
                        )
                        when {
                            best != null -> onProgress(
                                "GPS পাঠ চলছে… এখন পর্যন্ত সেরা নির্ভুলতা " +
                                    accuracyText(best.accuracyMeters)
                            )
                            event.fix.isMock && !reportedMock -> {
                                reportedMock = true
                                onProgress(
                                    "ভুয়া (mock) পাঠ বাদ দেওয়া হয়েছে; আসল " +
                                        "GPS পাঠের অপেক্ষা…"
                                )
                            }
                            event.fix.accuracyMeters == null && !reportedUnknown -> {
                                reportedUnknown = true
                                onProgress(
                                    "একটি পাঠের নির্ভুলতা অজানা, তা বাদ " +
                                        "দেওয়া হয়েছে; নতুন পাঠের অপেক্ষা…"
                                )
                            }
                        }
                    }
                    is CollectEvent.StartFailed -> {
                        startError = event.kind
                        break
                    }
                    CollectEvent.ProvidersOff -> {
                        providersOff = true
                        break
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } finally {
            // সফল/ব্যর্থ/বাতিল — সব পথে listener বন্ধ (leak বন্ধ)।
            runCatching { stopper() }
            channel.close()
        }
        return CollectOutcome(readings, sourceName(useFused), startError, providersOff)
    }

    private fun shouldStop(
        elapsedMs: Long,
        readings: List<PreciseFix>,
        purpose: LocationPurpose
    ): Boolean {
        if (elapsedMs >= MAX_WINDOW_MS) return true
        if (elapsedMs < MIN_WINDOW_MS) return false
        val best = PreciseLocationScoring.selectBest(
            readings, System.currentTimeMillis(), SystemClock.elapsedRealtimeNanos()
        ) ?: return false
        val acc = best.accuracyMeters ?: return false
        val target = if (purpose == LocationPurpose.MOSQUE)
            PreciseLocationScoring.MOSQUE_MAX_METERS
        else PreciseLocationScoring.GOOD_MAX_METERS
        if (acc <= target) return true
        // সতর্কতা-ব্যান্ডে থাকলে ২০ সেকেন্ডের বেশি অপেক্ষা নয়।
        if (purpose == LocationPurpose.GENERAL &&
            acc <= PreciseLocationScoring.WARNING_MAX_METERS &&
            elapsedMs >= WARNING_ACCEPT_MS
        ) return true
        return false
    }

    private fun sourceName(useFused: Boolean): String =
        if (useFused) "FusedLocationProvider" else "LocationManager"

    // ------------------------------------------------- ধারাবাহিক পর্যবেক্ষণ

    /** ধারাবাহিক পর্যবেক্ষণের হাতল; [close] করলেই listener বন্ধ। */
    class LocationWatch internal constructor(
        private val stopper: () -> Unit
    ) : AutoCloseable {
        @Volatile private var closed = false
        override fun close() {
            if (!closed) {
                closed = true
                runCatching { stopper() }
            }
        }
    }

    /**
     * মসজিদ service-এর ধারাবাহিক পর্যবেক্ষণ — একই engine (Fused প্রাথমিক,
     * Play services না থাকলে LocationManager)। অনুমতি/Location না থাকলে
     * null। Fused চালু ব্যর্থ হলে নিজে থেকে LocationManager-এ যায়।
     */
    fun startContinuous(
        context: Context,
        intervalMs: Long = 30_000L,
        minDistanceMeters: Float = 10f,
        onFix: (PreciseFix) -> Unit
    ): LocationWatch? {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!fine) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE)
            as? LocationManager ?: return null
        if (!isLocationEnabled(manager)) return null

        val holder = WatchHolder()
        val appContext = context.applicationContext
        fun startFallback() {
            if (holder.closed) return
            runCatching {
                holder.stopper = startLocationManager(
                    appContext, intervalMs, minDistanceMeters,
                    onFix = onFix, onProvidersOff = {}
                )
                if (holder.closed) holder.stopper()
            }
        }
        try {
            if (isPlayServicesAvailable(context)) {
                holder.stopper = startFused(
                    appContext, intervalMs, minDistanceMeters, onFix
                ) { startFallback() }
            } else {
                startFallback()
            }
        } catch (e: Exception) {
            startFallback()
        }
        return LocationWatch {
            holder.closed = true
            holder.stopper()
        }
    }

    private class WatchHolder {
        @Volatile var closed: Boolean = false
        @Volatile var stopper: () -> Unit = {}
    }

    // -------------------------------------------------------- provider

    private fun startFused(
        context: Context,
        intervalMs: Long,
        minDistanceMeters: Float,
        onFix: (PreciseFix) -> Unit,
        onStartFailed: (PreciseFailureKind) -> Unit
    ): () -> Unit {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY, intervalMs
        )
            .setMinUpdateIntervalMillis(minOf(intervalMs, 1_000L))
            .setMinUpdateDistanceMeters(minDistanceMeters)
            .setMaxUpdateDelayMillis(0L)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { onFix(it.toPreciseFix()) }
            }
        }
        @Suppress("MissingPermission")
        val task = client.requestLocationUpdates(
            request, callback, Looper.getMainLooper()
        )
        task.addOnFailureListener { e ->
            onStartFailed(
                if (e is SecurityException) PreciseFailureKind.NO_PERMISSION
                else PreciseFailureKind.UNAVAILABLE
            )
        }
        return { runCatching { client.removeLocationUpdates(callback) } }
    }

    private fun startLocationManager(
        context: Context,
        intervalMs: Long,
        minDistanceMeters: Float,
        onFix: (PreciseFix) -> Unit,
        onProvidersOff: () -> Unit
    ): () -> Unit {
        val manager = context.getSystemService(Context.LOCATION_SERVICE)
            as? LocationManager
            ?: throw IllegalStateException("no location service")
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER
        ).filter { provider ->
            runCatching {
                manager.getProvider(provider) != null &&
                    manager.isProviderEnabled(provider)
            }.getOrDefault(false)
        }
        if (providers.isEmpty()) throw IllegalStateException("no provider enabled")
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onFix(location.toPreciseFix())
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {
                val anyOn = providers.any {
                    runCatching { manager.isProviderEnabled(it) }.getOrDefault(false)
                }
                if (!anyOn) onProvidersOff()
            }
        }
        for (provider in providers) {
            @Suppress("MissingPermission")
            manager.requestLocationUpdates(
                provider, intervalMs, minDistanceMeters,
                listener, Looper.getMainLooper()
            )
        }
        return { runCatching { manager.removeUpdates(listener) } }
    }

    private fun isLocationEnabled(manager: LocationManager): Boolean =
        if (Build.VERSION.SDK_INT >= 28) {
            runCatching { manager.isLocationEnabled }.getOrDefault(false)
        } else {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .any {
                    runCatching { manager.isProviderEnabled(it) }
                        .getOrDefault(false)
                }
        }

    private fun isPlayServicesAvailable(context: Context): Boolean =
        runCatching {
            GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        }.getOrDefault(false)

    /** last-known শুধু ইঙ্গিতের জন্য; বাছাই/সংরক্ষণে কখনো নয়। */
    private fun lastKnownHint(manager: LocationManager): PreciseFix? {
        val now = System.currentTimeMillis()
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .mapNotNull { provider ->
                runCatching {
                    @Suppress("MissingPermission")
                    manager.getLastKnownLocation(provider)
                }.getOrNull()
            }
            .map { it.toPreciseFix() }
            .filter { !it.isMock && now - it.timeMs in 0..30 * 60 * 1000L }
            .minByOrNull { it.accuracyMeters ?: Float.MAX_VALUE }
    }

    private fun Location.toPreciseFix(): PreciseFix = PreciseFix(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else null,
        timeMs = time,
        elapsedRealtimeNanos = elapsedRealtimeNanos,
        provider = provider,
        isMock = if (Build.VERSION.SDK_INT >= 31) isMock
        else @Suppress("DEPRECATION") isFromMockProvider
    )
}
