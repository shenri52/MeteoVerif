package fr.meteoverif

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.view.inputmethod.InputMethodManager
import android.content.Context
import androidx.core.content.ContextCompat
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.Geocoder
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val isDarkMode: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private val ink: Int get() = if (isDarkMode) Color.rgb(232, 237, 245) else Color.rgb(28, 43, 66)
    private val muted: Int get() = if (isDarkMode) Color.rgb(169, 181, 198) else Color.rgb(103, 119, 142)
    private val blue: Int get() = if (isDarkMode) Color.rgb(112, 169, 255) else Color.rgb(38, 112, 220)
    private val page: Int get() = if (isDarkMode) Color.rgb(17, 24, 39) else Color.rgb(244, 247, 252)
    private val surface: Int get() = if (isDarkMode) Color.rgb(30, 41, 59) else Color.WHITE
    private val surfaceAlt: Int get() = if (isDarkMode) Color.rgb(39, 52, 72) else Color.rgb(245, 248, 253)
    private val dividerColor: Int get() = if (isDarkMode) Color.rgb(57, 70, 89) else Color.rgb(235, 239, 245)
    private val tableHeaderColor: Int get() = if (isDarkMode) Color.rgb(40, 54, 74) else Color.rgb(235, 241, 249)
    private val tableStripeColor: Int get() = if (isDarkMode) Color.rgb(34, 46, 64) else Color.rgb(248, 250, 253)
    private val chartGridColor: Int get() = if (isDarkMode) Color.rgb(55, 67, 84) else Color.rgb(229, 234, 241)
    private val chartAxisColor: Int get() = if (isDarkMode) Color.rgb(123, 139, 160) else Color.rgb(155, 166, 180)
    private val rainEmptyColor: Int get() = if (isDarkMode) Color.rgb(65, 78, 97) else Color.rgb(225, 231, 239)
    private val worker = Executors.newSingleThreadExecutor()
    private val updateCheckInProgress = java.util.concurrent.atomic.AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var cityInput: EditText
    private lateinit var searchStatus: TextView
    private lateinit var searchResults: LinearLayout
    private lateinit var searchPanel: LinearLayout
    private lateinit var selectedCity: TextView
    private lateinit var weatherStatus: TextView
    private lateinit var vigilanceContainer: LinearLayout
    private lateinit var providersContainer: LinearLayout
    private lateinit var outingsContainer: LinearLayout
    private var latestForecastSources: List<Pair<String, List<ForecastCardData>>> = emptyList()
    private var latestForecastStaleSources: List<String> = emptyList()
    private lateinit var comparisonContainer: LinearLayout
    private lateinit var rootLayout: LinearLayout
    private lateinit var mainScrollView: ScrollView
    private val navigationButtons = linkedMapOf<String, Button>()
    private val providerHourScrolls = mutableListOf<HorizontalScrollView>()
    private lateinit var refreshButton: Button
    private var latestForecastRefreshAt: Long? = null
    private var refreshInProgress = false
    private var departmentLookupInProgress = false
    private var outingAdvicePanel: LinearLayout? = null
    private var lastRenderedOutingVigilanceSignature: String? = null
    private var firstResume = true
    private var searchVisible = false
    private var updateReceiverRegistered = false
    private val updateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: android.content.Intent) {
            val id = intent.getLongExtra(android.app.DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
            if (id < 0 || id != prefs.getLong("update_download_id", -2L)) return

            // Le broadcast est reçu sur le fil principal : copie et vérifications sur le worker.
            val pendingResult = goAsync()
            try {
                worker.execute {
                    val verifiedFile = java.io.File(cacheDir, "updates/MeteoVerif-update-install.apk")
                    var manager: android.app.DownloadManager? = null
                    var verifiedUri: android.net.Uri? = null
                    var failureMessage: String? = null
                    try {
                        val downloadManager = getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
                        manager = downloadManager
                        val uri = downloadManager.getUriForDownloadedFile(id)
                        if (uri == null) {
                            failureMessage = "Téléchargement de la mise à jour impossible ou trop volumineux."
                        } else {
                            verifiedFile.parentFile?.mkdirs()
                            val copyResult = contentResolver.openInputStream(uri)?.use { input ->
                                verifiedFile.outputStream().use { output ->
                                    BoundedIo.copyAndSha256(input, output, 150L * 1024L * 1024L)
                                }
                            }
                            if (copyResult == null || copyResult.first <= 0L) {
                                failureMessage = "Téléchargement de la mise à jour impossible ou trop volumineux."
                            } else if (!verifyDownloadedUpdate(
                                    verifiedFile,
                                    prefs.getString("update_expected_sha256", null),
                                    copyResult.second
                                )) {
                                failureMessage = "Mise à jour refusée : empreinte ou signature Android non reconnue."
                            } else {
                                verifiedUri = androidx.core.content.FileProvider.getUriForFile(
                                    this@MainActivity,
                                    "$packageName.fileprovider",
                                    verifiedFile
                                )
                                prefs.edit().putString("pending_update_uri", verifiedUri.toString())
                                    .putBoolean("update_permission_prompted", false).apply()
                            }
                        }
                    } catch (_: Exception) {
                        failureMessage = "Impossible de préparer l'installation sécurisée."
                    } finally {
                        if (failureMessage != null) {
                            runCatching { verifiedFile.delete() }
                            runCatching { manager?.remove(id) }
                            runCatching {
                                prefs.edit().remove("update_download_id").remove("pending_update_uri")
                                    .remove("update_expected_sha256").remove("update_permission_prompted").apply()
                            }
                        }
                        // Always acknowledge the asynchronous broadcast, even if cleanup fails.
                        pendingResult.finish()
                    }

                    // The broadcast is finished before posting UI work; the system deadline
                    // does not include waiting for the main thread.
                    mainHandler.post {
                        if (isFinishing || isDestroyed) return@post
                        if (failureMessage != null) {
                            android.widget.Toast.makeText(this@MainActivity, failureMessage, android.widget.Toast.LENGTH_LONG).show()
                        } else if (verifiedUri != null) {
                            installPendingUpdateIfAllowed()
                        }
                    }
                }
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                pendingResult.finish()
                prefs.edit().remove("update_download_id").apply()
                android.widget.Toast.makeText(this@MainActivity, "Impossible de préparer l'installation sécurisée.", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Le thème Android natif suit automatiquement le réglage clair/sombre du téléphone.
        setTheme(if (isDarkMode) android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar)
        super.onCreate(savedInstanceState)
        window.statusBarColor = page
        window.navigationBarColor = page
        window.decorView.systemUiVisibility = if (isDarkMode) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        // Supprime l'ancien historique local associé à l'écran Fiabilité.
        deleteSharedPreferences("forecast_history")
        worker.execute { cleanupInstalledUpdateDownload() }
        rootLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(page) }
        mainScrollView = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(28))
        }
        mainScrollView.addView(content)
        rootLayout.addView(mainScrollView)
        setContentView(rootLayout)
        val updateFilter = android.content.IntentFilter(android.app.DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        ContextCompat.registerReceiver(
            this, updateReceiver, updateFilter, ContextCompat.RECEIVER_NOT_EXPORTED
        )
        updateReceiverRegistered = true

        val header = card().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(13), dp(12), dp(13))
            background = rounded(surface, 18)
        }
        header.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_brand_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Icône Météo 24h"
        }, LinearLayout.LayoutParams(dp(56), dp(48)))
        val brandText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), 0, 0, 0) }
        brandText.addView(title("Météo 24h", 19f).apply {
            setTextColor(blue); includeFontPadding = false; maxLines = 1; isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        header.addView(brandText, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "☰"; textSize = 25f; setTextColor(ink); gravity = Gravity.CENTER
            contentDescription = "Ouvrir le menu"
            setOnClickListener { showMainMenu(this) }
        }, LinearLayout.LayoutParams(dp(42), dp(46)))
        content.addView(header, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        val cityLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(8), dp(8))
            background = rounded(surface, 16)
            elevation = dp(1).toFloat()
        }
        selectedCity = label("Aucune ville sélectionnée", 14f, muted).apply {
            setSingleLine(true); ellipsize = android.text.TextUtils.TruncateAt.END
            setOnClickListener { if (!searchVisible) toggleCitySearch() }
        }
        cityLine.addView(selectedCity, LinearLayout.LayoutParams(0, -2, 1f))
        cityLine.addView(TextView(this).apply {
            text = "🔍"; textSize = 19f; gravity = Gravity.CENTER
            contentDescription = "Rechercher une ville"
            setOnClickListener { if (!searchVisible) toggleCitySearch() }
        }, LinearLayout.LayoutParams(dp(36), dp(40)))
        cityLine.addView(TextView(this).apply {
            text = "📍"; textSize = 22f; gravity = Gravity.CENTER
            contentDescription = "Utiliser ma position"
            setOnClickListener { locateMe() }
        }, LinearLayout.LayoutParams(dp(42), dp(40)))
        content.addView(cityLine)

        searchPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(10), 0, dp(4))
        }
        cityInput = EditText(this).apply {
            hint = "Ville ou code postal (ex. : Metz)"
            textSize = 15f
            setSingleLine(true)
            setPadding(dp(14), 0, dp(14), 0)
            background = rounded(surface, 12)
        }
        searchPanel.addView(cityInput, LinearLayout.LayoutParams(-1, dp(50)))
        searchPanel.addView(Button(this).apply {
            text = "Rechercher"; isAllCaps = false; textSize = 14f
            setTextColor(Color.WHITE); background = rounded(blue, 12)
            setOnClickListener { searchCities() }
        }, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(8) })
        searchStatus = label("", 12f, muted).apply { setPadding(0, dp(6), 0, dp(4)) }
        searchPanel.addView(searchStatus)
        searchResults = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        searchPanel.addView(searchResults)
        content.addView(searchPanel)

        refreshButton = Button(this).apply {
            text = "Actualiser"; isAllCaps = false; textSize = 14f
            setTextColor(Color.WHITE); background = rounded(blue, 12)
            setOnClickListener { refreshWeather(forceRefresh = true) }
        }
        content.addView(refreshButton, LinearLayout.LayoutParams(-1, dp(46)).apply {
            topMargin = dp(2); bottomMargin = dp(12)
        })
        weatherStatus = label("Chargement des prévisions…", 13f, muted)
        content.addView(weatherStatus)
        vigilanceContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(vigilanceContainer, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(8)
        })
        renderOfficialVigilanceCard()
        val quickNavigation = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(12))
        }
        fun quickAction(caption: String, action: () -> Unit) {
            val button = Button(this).apply {
                text = caption
                isAllCaps = false
                textSize = 12f
                minHeight = 0
                minimumHeight = 0
                setPadding(dp(4), 0, dp(4), 0)
                setOnClickListener {
                    updateNavigationSelection(caption)
                    action()
                }
            }
            navigationButtons[caption] = button
            quickNavigation.addView(button, LinearLayout.LayoutParams(0, dp(38), 1f).apply { rightMargin = dp(4) })
        }
        quickAction("Résumé") { showSummary() }
        quickAction("Détail") { showHourlyDetail() }
        quickAction("Sorties") { showOutingAdvice() }
        updateNavigationSelection("Résumé")
        content.addView(quickNavigation, LinearLayout.LayoutParams(-1, -2))
        comparisonContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // Preserve the 12 dp separation previously provided by the removed "En Bref" title.
            setPadding(0, dp(4), 0, 0)
        }
        content.addView(comparisonContainer)
        providersContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        content.addView(providersContainer)
        outingsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        content.addView(outingsContainer)
        val displayedVersion = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull()?.let { "Version $it" } ?: "Version inconnue"
        content.addView(label(displayedVersion, 11f, muted).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(22), 0, dp(4))
        })

        val savedCity = prefs.getString("city", null)
        selectedCity.text = savedCity?.substringBefore("\n") ?: "Aucune ville sélectionnée"
        if (!savedCity.isNullOrBlank()) {
            cityInput.setText(savedCity.substringBefore(","))
        } else {
            weatherStatus.text = "Choisissez une ville pour afficher les prévisions."
            searchVisible = true
            searchPanel.visibility = View.VISIBLE
        }
        if (!savedCity.isNullOrBlank()) refreshWeather()
    }

    override fun onResume() {
        super.onResume()
        if (firstResume) {
            firstResume = false
        } else if (::providersContainer.isInitialized) {
            renderOfficialVigilanceCard()
            refreshWeather()
        }
        installPendingUpdateIfAllowed()
        maybeCheckForUpdates()
    }

    override fun onPause() {
        super.onPause()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (::rootLayout.isInitialized && ::mainScrollView.isInitialized &&
            rootLayout.childCount > 0 && rootLayout.getChildAt(0) !== mainScrollView
        ) {
            rootLayout.removeAllViews()
            rootLayout.addView(mainScrollView)
            return
        }
        super.onBackPressed()
    }

    private fun showMainMenu(anchor: View) {
        val menu = PopupMenu(this, anchor)
        menu.menu.add("À propos").setOnMenuItemClickListener { showHelp(); true }
        menu.show()
    }

    private fun updateNavigationSelection(selected: String) {
        navigationButtons.forEach { (caption, button) ->
            val active = caption == selected
            button.setTextColor(if (active) Color.WHITE else blue)
            button.backgroundTintList = null
            button.background = GradientDrawable().apply {
                setColor(if (active) blue else surface)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), if (active) blue else chartAxisColor)
            }
            button.isSelected = active
            button.contentDescription = if (active) "$caption, sélectionné" else caption
            button.stateListAnimator = null
            button.elevation = 0f
        }
    }

    private fun showSummary() {
        comparisonContainer.visibility = View.VISIBLE
        providersContainer.visibility = View.GONE
        outingsContainer.visibility = View.GONE
        updateNavigationSelection("Résumé")
    }

    private fun showHourlyDetail() {
        comparisonContainer.visibility = View.GONE
        providersContainer.visibility = View.VISIBLE
        outingsContainer.visibility = View.GONE
        updateNavigationSelection("Détail")
    }

    private fun showOutingAdvice() {
        updateNavigationSelection("Sorties")
        comparisonContainer.visibility = View.GONE
        providersContainer.visibility = View.GONE
        outingsContainer.visibility = View.VISIBLE
        renderOutingAdviceContent()
    }


    private fun pruneVigilanceCache(
        prefs: android.content.SharedPreferences,
        departmentCode: String,
        today: java.time.LocalDate,
        tomorrow: java.time.LocalDate,
        now: Long
    ) {
        val editor = prefs.edit()
        val storedDepartment = prefs.getString("vigilance_level_department_code", null)
        if (storedDepartment != departmentCode) {
            listOf(
                "vigilance_level_department_code",
                "vigilance_current_day_date", "vigilance_current_day_level",
                "vigilance_current_day_checked_at", "vigilance_current_day_success_at",
                "vigilance_current_day_phenomena", "vigilance_current_day_phenomena_success_at",
                "vigilance_tomorrow_day_date", "vigilance_tomorrow_day_level",
                "vigilance_tomorrow_day_success_at", "vigilance_tomorrow_day_phenomena",
                "vigilance_tomorrow_day_phenomena_success_at", "vigilance_phenomena_last_attempt_at"
            ).forEach { key -> editor.remove(key) }
            editor.apply()
            return
        }

        fun purgeDay(prefix: String, expectedDate: java.time.LocalDate) {
            if (prefs.getString("${prefix}_date", null) != expectedDate.toString()) {
                listOf("date", "level", "checked_at", "success_at", "phenomena", "phenomena_success_at")
                    .forEach { editor.remove("${prefix}_${it}") }
                return
            }
            val levelAt = prefs.getLong("${prefix}_success_at", 0L)
            if (levelAt <= 0L || levelAt > now || now - levelAt > 6L * 60L * 60L * 1000L) {
                editor.remove("${prefix}_level").remove("${prefix}_success_at")
            }
            val phenomenaAt = prefs.getLong("${prefix}_phenomena_success_at", 0L)
            if (phenomenaAt <= 0L || phenomenaAt > now || now - phenomenaAt > 6L * 60L * 60L * 1000L) {
                editor.remove("${prefix}_phenomena").remove("${prefix}_phenomena_success_at")
            }
        }
        purgeDay("vigilance_current_day", today)
        purgeDay("vigilance_tomorrow_day", tomorrow)
        val lastAttempt = prefs.getLong("vigilance_phenomena_last_attempt_at", 0L)
        if (lastAttempt <= 0L || lastAttempt > now || now - lastAttempt > 6L * 60L * 60L * 1000L) {
            editor.remove("vigilance_phenomena_last_attempt_at")
        }
        editor.apply()
    }

    private fun updateOfficialVigilanceButtons(
        departmentCode: String,
        todayButton: Button,
        tomorrowButton: Button,
        updatedLabel: TextView,
        prefs: android.content.SharedPreferences,
        todayPhenomenaLabel: TextView,
        tomorrowPhenomenaLabel: TextView
    ) {
        val now = System.currentTimeMillis()
        val today = java.time.LocalDate.now(ZoneId.of("Europe/Paris"))
        val tomorrow = today.plusDays(1)
        val cachedCode = prefs.getString("vigilance_level_department_code", null)

        // At midnight, yesterday's bulletin for tomorrow becomes today's latest valid reading.
        val previousTomorrowLevel = prefs.getString("vigilance_tomorrow_day_level", null)
        val previousTomorrowPhenomena = prefs.getString("vigilance_tomorrow_day_phenomena", null)
        val previousTomorrowPhenomenaAt = prefs.getLong("vigilance_tomorrow_day_phenomena_success_at", 0L)
        val previousTomorrowAt = prefs.getLong(
            "vigilance_tomorrow_day_success_at",
            prefs.getLong("vigilance_current_day_checked_at", 0L)
        )
        if (cachedCode == departmentCode &&
            prefs.getString("vigilance_tomorrow_day_date", null) == today.toString() &&
            previousTomorrowLevel != null &&
            isVigilanceReadingUsable(previousTomorrowAt, now)
        ) {
            prefs.edit()
                .putString("vigilance_current_day_date", today.toString())
                .putString("vigilance_current_day_level", previousTomorrowLevel)
                .putLong("vigilance_current_day_success_at", previousTomorrowAt)
                .also {
                    if (previousTomorrowPhenomena != null) {
                        it.putString("vigilance_current_day_phenomena", previousTomorrowPhenomena)
                        it.putLong("vigilance_current_day_phenomena_success_at", previousTomorrowPhenomenaAt)
                    } else {
                        it.remove("vigilance_current_day_phenomena")
                            .remove("vigilance_current_day_phenomena_success_at")
                    }
                }
                .apply()
        }

        pruneVigilanceCache(prefs, departmentCode, today, tomorrow, now)

        val currentLevel = prefs.getString("vigilance_current_day_level", null)
            ?.let { runCatching { DepartmentVigilance.valueOf(it) }.getOrNull() }
        val currentCheckedAt = prefs.getLong("vigilance_current_day_checked_at", 0L)
        val currentPhenomena = decodeVigilancePhenomena(
            prefs.getString("vigilance_current_day_phenomena", null)
        )
        val currentSuccessAt = prefs.getLong("vigilance_current_day_success_at", currentCheckedAt)
        val currentMatchesDate = cachedCode == departmentCode &&
            prefs.getString("vigilance_current_day_date", null) == today.toString()
        val currentUsable = currentMatchesDate && currentLevel != null &&
            isVigilanceReadingUsable(currentSuccessAt, now)
        val currentPhenomenaSuccessAt = prefs.getLong("vigilance_current_day_phenomena_success_at", 0L)
        val currentPhenomenaUsable = currentMatchesDate && currentPhenomena != null &&
            isVigilanceReadingUsable(currentPhenomenaSuccessAt, now)

        val tomorrowLevel = prefs.getString("vigilance_tomorrow_day_level", null)
            ?.let { runCatching { DepartmentVigilance.valueOf(it) }.getOrNull() }
        val tomorrowPhenomena = decodeVigilancePhenomena(
            prefs.getString("vigilance_tomorrow_day_phenomena", null)
        )
        val tomorrowSuccessAt = prefs.getLong("vigilance_tomorrow_day_success_at", currentCheckedAt)
        val tomorrowMatchesDate = cachedCode == departmentCode &&
            prefs.getString("vigilance_tomorrow_day_date", null) == tomorrow.toString()
        val tomorrowUsable = tomorrowMatchesDate && tomorrowLevel != null &&
            isVigilanceReadingUsable(tomorrowSuccessAt, now)
        val tomorrowPhenomenaSuccessAt = prefs.getLong("vigilance_tomorrow_day_phenomena_success_at", 0L)
        val tomorrowPhenomenaUsable = tomorrowMatchesDate && tomorrowPhenomena != null &&
            isVigilanceReadingUsable(tomorrowPhenomenaSuccessAt, now)

        fun renderCachedButtons() {
            if (currentUsable) {
                applyOfficialVigilanceButton(
                    todayButton, formatVigilanceDate(today), currentLevel!!, currentSuccessAt,
                    stale = now - currentSuccessAt > 15L * 60L * 1000L
                )
            } else {
                applyOfficialVigilanceUnavailableButton(todayButton, formatVigilanceDate(today))
            }
            if (tomorrowUsable) {
                applyOfficialVigilanceButton(
                    tomorrowButton, formatVigilanceDate(tomorrow), tomorrowLevel!!, tomorrowSuccessAt,
                    stale = now - tomorrowSuccessAt > 15L * 60L * 1000L
                )
            } else {
                applyOfficialVigilanceUnavailableButton(tomorrowButton, formatVigilanceDate(tomorrow))
            }
            val latestReadAt = listOfNotNull(
                currentSuccessAt.takeIf { currentUsable },
                tomorrowSuccessAt.takeIf { tomorrowUsable }
            ).maxOrNull()
            updatedLabel.text = latestReadAt?.let { readAt ->
                val time = Instant.ofEpochMilli(readAt).atZone(ZoneId.of("Europe/Paris"))
                    .format(DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE))
                "Actualisé à $time"
            } ?: "Actualisation indisponible"
            renderVigilancePhenomena(
                todayPhenomenaLabel, currentPhenomena.takeIf { currentPhenomenaUsable },
                !currentPhenomenaUsable || now - currentPhenomenaSuccessAt > 15L * 60L * 1000L
            )
            renderVigilancePhenomena(
                tomorrowPhenomenaLabel, tomorrowPhenomena.takeIf { tomorrowPhenomenaUsable },
                !tomorrowPhenomenaUsable || now - tomorrowPhenomenaSuccessAt > 15L * 60L * 1000L
            )
        }

        renderCachedButtons()
        // Throttle requests from the last attempt, including when a bulletin is unavailable.
        val nonGreenPhenomenaMissing =
            (currentUsable && currentLevel != DepartmentVigilance.GREEN && !currentPhenomenaUsable) ||
                (tomorrowUsable && tomorrowLevel != DepartmentVigilance.GREEN && !tomorrowPhenomenaUsable)
        val lastPhenomenaAttemptAt = prefs.getLong("vigilance_phenomena_last_attempt_at", 0L)
        val phenomenaRetryDue = now - lastPhenomenaAttemptAt >= 2L * 60L * 1000L
        val cacheIsFresh = currentMatchesDate &&
            now - currentCheckedAt in 0..15L * 60L * 1000L &&
            (!nonGreenPhenomenaMissing || !phenomenaRetryDue)
        if (cacheIsFresh) {
            outingAdvicePanel?.let { renderOutingAdviceSection(it) }
            return
        }

        worker.execute {
            val levels = runCatching {
                MeteoFranceVigilanceClient.fetchCurrentAndNextDayLevels(departmentCode, today)
            }.getOrNull()
            mainHandler.post {
                if (isFinishing || isDestroyed ||
                    prefs.getString("vigilance_department_code", null) != departmentCode ||
                    todayButton.parent == null || tomorrowButton.parent == null
                ) return@post

                val checkedAt = System.currentTimeMillis()
                val sameCurrentCache = currentMatchesDate && currentLevel != null &&
                    checkedAt - currentSuccessAt in 0..6L * 60L * 60L * 1000L
                val sameTomorrowCache = tomorrowMatchesDate && tomorrowLevel != null &&
                    checkedAt - tomorrowSuccessAt in 0..6L * 60L * 60L * 1000L
                val sameCurrentPhenomenaCache = currentMatchesDate && currentPhenomena != null &&
                    checkedAt - currentPhenomenaSuccessAt in 0..6L * 60L * 60L * 1000L
                val sameTomorrowPhenomenaCache = tomorrowMatchesDate && tomorrowPhenomena != null &&
                    checkedAt - tomorrowPhenomenaSuccessAt in 0..6L * 60L * 60L * 1000L

                val editor = prefs.edit()
                    .putLong("vigilance_phenomena_last_attempt_at", checkedAt)
                    .putString("vigilance_level_department_code", departmentCode)
                    .putString("vigilance_current_day_date", today.toString())
                    .putString("vigilance_tomorrow_day_date", tomorrow.toString())
                    .putLong("vigilance_current_day_checked_at", checkedAt)
                if (levels?.today != null) {
                    editor.putString("vigilance_current_day_level", levels.today.name)
                        .putLong("vigilance_current_day_success_at", checkedAt)
                } else if (sameCurrentCache) {
                    editor.putLong("vigilance_current_day_success_at", currentSuccessAt)
                } else {
                    editor.remove("vigilance_current_day_level")
                        .remove("vigilance_current_day_success_at")
                }
                if (levels?.todayPhenomena != null) {
                    editor.putString("vigilance_current_day_phenomena", encodeVigilancePhenomena(levels.todayPhenomena))
                        .putLong("vigilance_current_day_phenomena_success_at", checkedAt)
                } else if (levels != null || !sameCurrentPhenomenaCache) {
                    // A parsed bulletin with incomplete phenomenon details invalidates
                    // the old snapshot; only a failed whole-page refresh may reuse it.
                    editor.remove("vigilance_current_day_phenomena")
                        .remove("vigilance_current_day_phenomena_success_at")
                }
                if (levels?.tomorrow != null) {
                    editor.putString("vigilance_tomorrow_day_level", levels.tomorrow.name)
                        .putLong("vigilance_tomorrow_day_success_at", checkedAt)
                } else if (sameTomorrowCache) {
                    editor.putLong("vigilance_tomorrow_day_success_at", tomorrowSuccessAt)
                } else {
                    editor.remove("vigilance_tomorrow_day_level")
                        .remove("vigilance_tomorrow_day_success_at")
                }
                if (levels?.tomorrowPhenomena != null) {
                    editor.putString("vigilance_tomorrow_day_phenomena", encodeVigilancePhenomena(levels.tomorrowPhenomena))
                        .putLong("vigilance_tomorrow_day_phenomena_success_at", checkedAt)
                } else if (levels != null || !sameTomorrowPhenomenaCache) {
                    editor.remove("vigilance_tomorrow_day_phenomena")
                        .remove("vigilance_tomorrow_day_phenomena_success_at")
                }
                editor.apply()

                val displayedToday = levels?.today ?: if (sameCurrentCache) currentLevel else null
                val displayedTomorrow = levels?.tomorrow ?: if (sameTomorrowCache) tomorrowLevel else null
                val todayReadAt = if (levels?.today != null) checkedAt else currentSuccessAt
                val tomorrowReadAt = if (levels?.tomorrow != null) checkedAt else tomorrowSuccessAt
                val displayedTodayPhenomena = levels?.todayPhenomena
                    ?: if (levels == null && sameCurrentPhenomenaCache) currentPhenomena else null
                val displayedTomorrowPhenomena = levels?.tomorrowPhenomena
                    ?: if (levels == null && sameTomorrowPhenomenaCache) tomorrowPhenomena else null

                if (displayedToday != null) {
                    applyOfficialVigilanceButton(
                        todayButton, formatVigilanceDate(today), displayedToday, todayReadAt,
                        stale = levels?.today == null
                    )
                } else {
                    applyOfficialVigilanceUnavailableButton(todayButton, formatVigilanceDate(today))
                }
                if (displayedTomorrow != null) {
                    applyOfficialVigilanceButton(
                        tomorrowButton, formatVigilanceDate(tomorrow), displayedTomorrow, tomorrowReadAt,
                        stale = levels?.tomorrow == null
                    )
                } else {
                    applyOfficialVigilanceUnavailableButton(tomorrowButton, formatVigilanceDate(tomorrow))
                }

                val latestReadAt = listOfNotNull(
                    todayReadAt.takeIf { displayedToday != null },
                    tomorrowReadAt.takeIf { displayedTomorrow != null }
                ).maxOrNull()
                updatedLabel.text = latestReadAt?.let { readAt ->
                    val time = Instant.ofEpochMilli(readAt).atZone(ZoneId.of("Europe/Paris"))
                        .format(DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE))
                    "Actualisé à $time"
                } ?: "Actualisation indisponible"
                renderVigilancePhenomena(
                    todayPhenomenaLabel, displayedTodayPhenomena,
                    displayedTodayPhenomena != null &&
                        checkedAt - (if (levels?.todayPhenomena != null) checkedAt else currentPhenomenaSuccessAt) >
                            15L * 60L * 1000L
                )
                renderVigilancePhenomena(
                    tomorrowPhenomenaLabel, displayedTomorrowPhenomena,
                    displayedTomorrowPhenomena != null &&
                        checkedAt - (if (levels?.tomorrowPhenomena != null) checkedAt else tomorrowPhenomenaSuccessAt) >
                            15L * 60L * 1000L
                )
                outingAdvicePanel?.let { renderOutingAdviceSection(it) }
            }
        }
    }


    private fun encodeVigilancePhenomena(
        phenomena: Map<VigilancePhenomenon, DepartmentVigilance>
    ): String = phenomena.entries.sortedBy { it.key.ordinal }
        .joinToString(";") { "${it.key.name}=${it.value.name}" }

    private fun decodeVigilancePhenomena(raw: String?): Map<VigilancePhenomenon, DepartmentVigilance>? {
        if (raw == null) return null
        if (raw.isBlank()) return emptyMap()
        val result = linkedMapOf<VigilancePhenomenon, DepartmentVigilance>()
        raw.split(';').forEach { item ->
            val parts = item.split('=', limit = 2)
            if (parts.size != 2) return null
            val phenomenon = runCatching { VigilancePhenomenon.valueOf(parts[0]) }.getOrNull()
                ?: return null
            val level = runCatching { DepartmentVigilance.valueOf(parts[1]) }.getOrNull()
                ?: return null
            result[phenomenon] = level
        }
        return result
    }

    private fun renderVigilancePhenomena(
        view: TextView,
        phenomena: Map<VigilancePhenomenon, DepartmentVigilance>?,
        stale: Boolean
    ) {
        val builder = android.text.SpannableStringBuilder()
        when {
            phenomena == null -> builder.append("Phénomènes indisponibles")
            phenomena.isEmpty() -> builder.append("Aucun phénomène en vigilance.")
            else -> {
                phenomena.entries.sortedBy { it.key.ordinal }.forEachIndexed { index, entry ->
                    if (index > 0) builder.append("  •  ")
                    val start = builder.length
                    builder.append(entry.key.label).append(" — ")
                    val levelStart = builder.length
                    builder.append(entry.value.label)
                    val color = when (entry.value) {
                        DepartmentVigilance.GREEN -> Color.rgb(0, 132, 61)
                        DepartmentVigilance.YELLOW -> Color.rgb(170, 125, 0)
                        DepartmentVigilance.ORANGE -> Color.rgb(220, 100, 0)
                        DepartmentVigilance.RED -> Color.rgb(200, 25, 30)
                    }
                    // Color the phenomenon and its associated vigilance level consistently.
                    builder.setSpan(
                        android.text.style.ForegroundColorSpan(color),
                        start, builder.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    builder.setSpan(
                        android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                        levelStart, builder.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }
        }
        if (stale && phenomena != null) builder.append("  ·  dernière donnée valide")
        view.text = builder
    }

    private fun formatVigilanceDate(date: java.time.LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE))
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.FRANCE) else it.toString() }

    private fun applyOfficialVigilanceUnavailableButton(button: Button, dayLabel: String) {
        button.text = "Indisponible"
        button.contentDescription = "$dayLabel, vigilance indisponible"
        button.setTextColor(Color.WHITE)
        button.background = rounded(Color.rgb(105, 112, 124), 12)
    }

    private fun officialVigilanceForDate(
        date: java.time.LocalDate,
        departmentCode: String?
    ): DepartmentVigilance? {
        if (departmentCode.isNullOrBlank()) return null
        val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        val today = java.time.LocalDate.now(ZoneId.of("Europe/Paris"))
        val now = System.currentTimeMillis()
        val checkedAt = prefs.getLong("vigilance_current_day_checked_at", 0L)
        if (prefs.getString("vigilance_level_department_code", null) != departmentCode ||
            prefs.getString("vigilance_current_day_date", null) != today.toString()
        ) return null

        val levelAndReadAt = when (date) {
            today -> prefs.getString("vigilance_current_day_level", null) to
                prefs.getLong("vigilance_current_day_success_at", checkedAt)
            today.plusDays(1) -> if (
                prefs.getString("vigilance_tomorrow_day_date", null) == date.toString()
            ) {
                prefs.getString("vigilance_tomorrow_day_level", null) to
                    prefs.getLong("vigilance_tomorrow_day_success_at", checkedAt)
            } else null to 0L
            else -> null to 0L
        }
        val (levelName, readAt) = levelAndReadAt
        if (levelName == null || !isVigilanceReadingUsable(readAt, now)) return null
        return runCatching { DepartmentVigilance.valueOf(levelName) }.getOrNull()
    }

    private fun officialVigilancePhenomenaForDate(
        date: java.time.LocalDate,
        departmentCode: String?
    ): Map<VigilancePhenomenon, DepartmentVigilance>? {
        if (departmentCode.isNullOrBlank()) return null
        val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        val today = java.time.LocalDate.now(ZoneId.of("Europe/Paris"))
        val now = System.currentTimeMillis()
        if (prefs.getString("vigilance_level_department_code", null) != departmentCode ||
            prefs.getString("vigilance_current_day_date", null) != today.toString()
        ) return null

        val rawAndReadAt = when (date) {
            today -> prefs.getString("vigilance_current_day_phenomena", null) to
                prefs.getLong("vigilance_current_day_phenomena_success_at", 0L)
            today.plusDays(1) -> if (
                prefs.getString("vigilance_tomorrow_day_date", null) == date.toString()
            ) {
                prefs.getString("vigilance_tomorrow_day_phenomena", null) to
                    prefs.getLong("vigilance_tomorrow_day_phenomena_success_at", 0L)
            } else null to 0L
            else -> null to 0L
        }
        val (raw, readAt) = rawAndReadAt
        if (raw == null || !isVigilanceReadingUsable(readAt, now)) return null
        return decodeVigilancePhenomena(raw)
    }

    private fun buildOutingWhyDetails(
        hours: List<OutingHourInput>,
        advice: OutingAdvice,
        departmentCode: String?
    ): CharSequence {
        val result = android.text.SpannableStringBuilder(
            OutingAssessment.details(hours, advice)
        )
        val zone = ZoneId.of("Europe/Paris")
        hours.map { it.validAt.atZone(zone).toLocalDate() }.distinct().forEach { date ->
            val dateLabel = formatVigilanceDate(date)
            val level = officialVigilanceForDate(date, departmentCode)
            if (level == DepartmentVigilance.GREEN) return@forEach
            result.append("\n\nPhénomènes en vigilance — ").append(dateLabel).append(" : ")
            val phenomena = officialVigilancePhenomenaForDate(date, departmentCode)
            if (phenomena == null) {
                result.append("indisponibles.")
            } else if (phenomena.isEmpty()) {
                result.append("aucun.")
            } else {
                phenomena.entries.sortedBy { it.key.ordinal }.forEachIndexed { index, entry ->
                    if (index > 0) result.append("  •  ")
                    val start = result.length
                    result.append(entry.key.label).append(" — ")
                    val levelStart = result.length
                    result.append(entry.value.label)
                    val color = when (entry.value) {
                        DepartmentVigilance.GREEN -> Color.rgb(0, 132, 61)
                        DepartmentVigilance.YELLOW -> Color.rgb(170, 125, 0)
                        DepartmentVigilance.ORANGE -> Color.rgb(220, 100, 0)
                        DepartmentVigilance.RED -> Color.rgb(200, 25, 30)
                    }
                    // Match the phenomenon name and its level to the official vigilance color.
                    result.setSpan(
                        android.text.style.ForegroundColorSpan(color),
                        start, result.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    result.setSpan(
                        android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                        levelStart, result.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }
        }
        return result
    }

    private fun buildComfortRiskInputs(): List<ForecastAssessmentInput> =
        latestForecastSources.flatMap { (provider, forecasts) ->
            forecasts.mapNotNull { forecast -> forecast.toComfortRiskInput(provider) }
        }

    private fun applyOfficialVigilanceButton(
        button: Button,
        dayLabel: String,
        level: DepartmentVigilance,
        readAt: Long,
        stale: Boolean
    ) {
        val backgroundColor = when (level) {
            DepartmentVigilance.GREEN -> Color.rgb(0, 132, 61)
            DepartmentVigilance.YELLOW -> Color.rgb(255, 237, 0)
            DepartmentVigilance.ORANGE -> Color.rgb(245, 130, 32)
            DepartmentVigilance.RED -> Color.rgb(227, 30, 36)
        }
        val foregroundColor = if (
            level == DepartmentVigilance.YELLOW || level == DepartmentVigilance.ORANGE
        ) Color.BLACK else Color.WHITE
        val readTime = Instant.ofEpochMilli(readAt)
            .atZone(ZoneId.of("Europe/Paris"))
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE))
        val readDescription = if (stale) "dernière lecture $readTime" else "lue à $readTime"
        button.text = level.label
        button.contentDescription = "$dayLabel, vigilance ${level.label}, $readDescription"
        button.setTextColor(foregroundColor)
        button.background = rounded(backgroundColor, 12)
    }

    private fun renderOfficialVigilanceCard() {
        if (!::vigilanceContainer.isInitialized) return
        vigilanceContainer.removeAllViews()
        addOfficialVigilanceCard()
    }

    private fun addOfficialVigilanceCard() {
        val panel = card()
        panel.addView(title("Vigilance officielle - Météo-France", 15f).apply {
            setTextColor(blue)
            setPadding(0, 0, 0, dp(6))
        })

        val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        val departmentCode = prefs.getString("vigilance_department_code", null)
            ?.takeIf { it.matches(Regex("(?:[0-9]{2,3}|2A|2B)")) }

        if (departmentCode == null) {
            val status = label("Détermination du département de la ville sélectionnée…", 12f, muted)
            panel.addView(status)
            val latitude = prefs.getString("latitude", null)?.toDoubleOrNull()
            val longitude = prefs.getString("longitude", null)?.toDoubleOrNull()

            if (latitude == null || longitude == null) {
                status.text = "Sélectionnez une commune française pour afficher sa vigilance départementale."
            } else if (!departmentLookupInProgress) {
                departmentLookupInProgress = true
                worker.execute {
                    val resolvedCode = runCatching {
                        DepartmentLookup.findDepartmentCode(latitude, longitude)
                    }.getOrNull()
                    val resolvedDetails = resolvedCode?.let { code ->
                        runCatching { DepartmentLookup.findDepartmentDetails(code) }.getOrNull()
                    }
                    val resolvedName = resolvedDetails?.first
                    val resolvedPageSlug = resolvedDetails?.second
                    mainHandler.post {
                        departmentLookupInProgress = false
                        if (isFinishing || isDestroyed) return@post
                        val sameLocation =
                            prefs.getString("latitude", null)?.toDoubleOrNull() == latitude &&
                            prefs.getString("longitude", null)?.toDoubleOrNull() == longitude
                        if (!sameLocation) {
                            renderOfficialVigilanceCard()
                            if (outingsContainer.visibility == View.VISIBLE) renderOutingAdviceContent()
                            return@post
                        }
                        if (!resolvedCode.isNullOrBlank()) {
                            prefs.edit()
                                .putString("vigilance_department_code", resolvedCode)
                                .putString("vigilance_department_name", resolvedName)
                                .putString("vigilance_department_page_slug", resolvedPageSlug)
                                .apply()
                            renderOfficialVigilanceCard()
                        } else {
                            status.text = "Département indisponible. Vérifiez la connexion puis réessayez."
                        }
                    }
                }
            }
            panel.addView(Button(this).apply {
                text = "Réessayer la recherche du département"
                isAllCaps = false
                textSize = 12f
                setOnClickListener {
                    if (!departmentLookupInProgress && !isFinishing && !isDestroyed) {
                        renderOfficialVigilanceCard()
                    }
                }
            }, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(6) })
        } else {
            val departmentName = prefs.getString("vigilance_department_name", null)
                ?.takeIf { it.isNotBlank() } ?: "Département $departmentCode"
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            header.addView(label("$departmentName ($departmentCode)", 13f, ink, true), 
                LinearLayout.LayoutParams(0, -2, 1f))
            val updatedLabel = label("Actualisation…", 11f, muted).apply {
                gravity = Gravity.END
                textAlignment = View.TEXT_ALIGNMENT_VIEW_END
                maxLines = 1
            }
            header.addView(updatedLabel, LinearLayout.LayoutParams(-2, -2))
            panel.addView(header, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(10)
            })

            val todayDate = label(formatVigilanceDate(java.time.LocalDate.now(ZoneId.of("Europe/Paris"))), 12f, ink, true)
            val tomorrowDate = label(formatVigilanceDate(java.time.LocalDate.now(ZoneId.of("Europe/Paris")).plusDays(1)), 12f, ink, true)
            todayDate.maxLines = 1
            tomorrowDate.maxLines = 1
            todayDate.ellipsize = android.text.TextUtils.TruncateAt.END
            tomorrowDate.ellipsize = android.text.TextUtils.TruncateAt.END
            todayDate.gravity = Gravity.CENTER
            tomorrowDate.gravity = Gravity.CENTER
            val dates = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(8), 0, dp(8), 0)
            }
            // Preserve the established order: today on the left, tomorrow on the right.
            dates.addView(todayDate, LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginEnd = dp(4)
            })
            dates.addView(tomorrowDate, LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginStart = dp(4)
            })
            panel.addView(dates, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(2)
            })
            val buttons = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
                setPadding(dp(8), 0, dp(8), 0)
            }
            fun createVigilanceButton(forTomorrow: Boolean): Button = Button(this).apply {
                isAllCaps = false
                textSize = 12f
                maxLines = 2
                minHeight = 0
                minimumHeight = 0
                setPadding(dp(4), 0, dp(4), 0)
                setOnClickListener {
                    val departmentSlug = prefs.getString("vigilance_department_page_slug", null)
                    val officialPageUrl = DepartmentLookup.departmentPageUrl(
                        departmentCode, departmentSlug, forTomorrow
                    )
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(officialPageUrl)))
                    }.onFailure {
                        android.widget.Toast.makeText(
                            this@MainActivity,
                            "Impossible d'ouvrir la page Météo-France.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            val todayButton = createVigilanceButton(forTomorrow = false)
            val tomorrowButton = createVigilanceButton(forTomorrow = true)
            // Equal outer and central gaps; the two buttons share the remaining width.
            // Their dates use the same columns and are centered directly above them.
            // Keep today on the left and tomorrow on the right, as before.
            buttons.addView(todayButton, LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                marginEnd = dp(4)
            })
            buttons.addView(tomorrowButton, LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                marginStart = dp(4)
            })
            panel.addView(buttons)
            val todayPhenomenaLabel = label("", 11f, muted).apply {
                contentDescription = "Phénomènes de vigilance d'aujourd'hui"
                gravity = Gravity.START
                setPadding(0, dp(7), 0, dp(2))
            }
            val tomorrowPhenomenaLabel = label("", 11f, muted).apply {
                contentDescription = "Phénomènes de vigilance de demain"
                gravity = Gravity.START
                setPadding(0, dp(7), 0, dp(2))
            }
            val phenomenaColumns = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
                setPadding(dp(8), 0, dp(8), 0)
            }
            phenomenaColumns.addView(todayPhenomenaLabel, LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginEnd = dp(4)
            })
            phenomenaColumns.addView(tomorrowPhenomenaLabel, LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginStart = dp(4)
            })
            panel.addView(phenomenaColumns)
            updateOfficialVigilanceButtons(
                departmentCode, todayButton, tomorrowButton, updatedLabel, prefs,
                todayPhenomenaLabel, tomorrowPhenomenaLabel
            )

            panel.addView(justifiedLabel(
                "Si le niveau de vigilance ne peut être vérifié, le bouton conserve une couleur neutre.",
                10f, muted
            ).apply { setPadding(0, dp(6), 0, 0) })

            // Older installations may already have the department code but lack its name or page slug.
            if ((prefs.getString("vigilance_department_name", null).isNullOrBlank() ||
                    prefs.getString("vigilance_department_page_slug", null).isNullOrBlank()) &&
                !departmentLookupInProgress
            ) {
                departmentLookupInProgress = true
                worker.execute {
                    val resolvedDetails = runCatching {
                        DepartmentLookup.findDepartmentDetails(departmentCode)
                    }.getOrNull()
                    mainHandler.post {
                        departmentLookupInProgress = false
                        if (isFinishing || isDestroyed) return@post
                        if (prefs.getString("vigilance_department_code", null) != departmentCode) {
                            renderOfficialVigilanceCard()
                            return@post
                        }
                        if (resolvedDetails != null) {
                            val (resolvedName, resolvedPageSlug) = resolvedDetails
                            prefs.edit().apply {
                                if (prefs.getString("vigilance_department_name", null).isNullOrBlank()) {
                                    putString("vigilance_department_name", resolvedName)
                                }
                                if (prefs.getString("vigilance_department_page_slug", null).isNullOrBlank() &&
                                    !resolvedPageSlug.isNullOrBlank()
                                ) {
                                    putString("vigilance_department_page_slug", resolvedPageSlug)
                                }
                            }.apply()
                            renderOfficialVigilanceCard()
                        }
                    }
                }
            }
        }

        vigilanceContainer.addView(panel, LinearLayout.LayoutParams(-1, -2))
    }

    private fun renderOutingAdviceContent() {
        lastRenderedOutingVigilanceSignature = null
        outingsContainer.removeAllViews()
        outingAdvicePanel = null

        val outingPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        outingAdvicePanel = outingPanel
        outingsContainer.addView(outingPanel)
        renderOutingAdviceSection(outingPanel)
    }

    /**
     * Outing periods cover all 24 hours. Day/night only changes the icon and
     * separates adjacent periods; it never excludes an hourly assessment.
     */
    private fun renderOutingAdviceSection(container: LinearLayout) {
        val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        val departmentCode = prefs.getString("vigilance_department_code", null)
        val timezone = SafeTimeZone.from(prefs.getString("timezone", "Europe/Paris")).id
        val zone = SafeTimeZone.from(timezone)
        val periodStart = java.time.ZonedDateTime.now(zone)
            .withMinute(0).withSecond(0).withNano(0).toInstant()
        // A new reading timestamp does not require rebuilding cards when the
        // official levels themselves are unchanged.
        val vigilanceSignature = buildString {
            append(departmentCode).append('|').append(zone.id).append('|').append(periodStart.epochSecond)
            (0 until 24).forEach { index ->
                val date = periodStart.plusSeconds(index * 3600L).atZone(zone).toLocalDate()
                append('|').append(date).append(':').append(officialVigilanceForDate(date, departmentCode))
                append(':').append(officialVigilancePhenomenaForDate(date, departmentCode))
            }
        }
        if (container.childCount > 0 && lastRenderedOutingVigilanceSignature == vigilanceSignature) return
        lastRenderedOutingVigilanceSignature = vigilanceSignature

        container.removeAllViews()
        container.addView(sectionTitle("Avis de sortie"))
        container.addView(label(
            "☀️ Jour  •  🌙 Nuit — les prévisions sont évaluées sur 24 h.",
            11f, muted
        ).apply { setPadding(0, 0, 0, dp(8)) })

        // Infoclimat/GFS exposes 3-hour precipitation accumulations, not an
        // hourly rain vote; its real interval remains assessed by the shared engine.
        val hourlySources = latestForecastSources.filter { it.first != "Infoclimat" }
        val latitude = prefs.getString("latitude", null)?.toDoubleOrNull()
        val longitude = prefs.getString("longitude", null)?.toDoubleOrNull()
        // Keep the previous 24 h + 3 h look-ahead for outing assessments.
        // The added 48 h summary must not alter persistent-rain decisions in Sorties.
        val outingAssessmentEnd = periodStart.plusSeconds(27 * 3600L)
        val outingInputs = buildComfortRiskInputs().filter {
            !it.validAt.isBefore(periodStart) && !it.validAt.isAfter(outingAssessmentEnd)
        }
        val inputs = ComfortRiskAssessment.markPersistentRain(outingInputs)
        val forecastsByProvider = hourlySources.associate { (name, forecasts) ->
            name to forecasts.associateBy { it.slotKey }
        }
        val rainByProvider = hourlySources.associate { (name, forecasts) ->
            name to forecasts.mapNotNull { forecast ->
                val displayInstant = forecast.precipitationDisplayInstant() ?: return@mapNotNull null
                if (forecast.precipitationIntervalSeconds != 3600L) return@mapNotNull null
                val rainSignal = forecast.rainIntensityMmPerHour?.let { it >= 0.3 }
                    ?: forecast.precipitationProbabilityForDisplay?.let { it >= 40 }
                    ?: return@mapNotNull null
                displayInstant to rainSignal
            }.toMap()
        }

        val modelHoursByInstant = (0 until 24).associate { index ->
            val instant = periodStart.plusSeconds(index * 3600L)
            instant to ComfortRiskAssessment.assessHour(
                instant, inputs, officialVigilanceForDate(instant.atZone(zone).toLocalDate(), departmentCode)
            )
        }
        val assessedHours = (0 until 24).map { index ->
            val instant = periodStart.plusSeconds(index * 3600L)
            val modelHour = modelHoursByInstant.getValue(instant)
            val modelSignals = hourlySources.mapNotNull { source ->
                val family = OutingAssessment.familyForProvider(source.first) ?: return@mapNotNull null
                val forecast = forecastsByProvider[source.first]?.get(instant.toString())
                val modelAssessment = modelHour.models.firstOrNull { it.provider == source.first }
                val rainExpected = rainByProvider[source.first]?.get(instant)
                // Only genuine one-hour intervals may vote in hourly outing advice.
                // Three-hour accumulations remain available to comfort assessment,
                // which evaluates their real duration without inventing hourly values.
                val hasHourlyPrecipitation = forecast?.precipitationIntervalSeconds == 3600L
                val wind = forecast?.windKmh?.takeIf { it.isFinite() && it >= 0.0 }
                val gust = forecast?.gustKmh?.takeIf { it.isFinite() && it >= 0.0 }
                val temperatureAvailable = forecast?.temperature?.isFinite() == true
                val thermalAvailable = modelAssessment?.temperature?.let {
                    it.comfort != null
                } == true
                if (rainExpected == null && wind == null && gust == null &&
                    !temperatureAvailable && !thermalAvailable
                ) {
                    null
                } else {
                    OutingModelSignal(
                        family = family,
                        rainExpected = rainExpected,
                        windKmh = wind,
                        temperatureAvailable = temperatureAvailable,
                        thermalAvailable = thermalAvailable,
                        rainIntensityMmPerHour = forecast?.rainIntensityMmPerHour
                            ?.takeIf { hasHourlyPrecipitation },
                        rainAmountMm = forecast?.precipitationMmValidated
                            ?.takeIf { hasHourlyPrecipitation },
                        gustKmh = gust
                    )
                }
            }
            OutingHourInput(
                validAt = instant,
                comfort = modelHour.comfort,
                officialVigilance = modelHour.officialVigilance,
                thermalComfort = modelHour.models.mapNotNull { it.temperature.comfort }
                    .maxByOrNull { it.rank },
                dangerousPhenomenon = modelHour.models.any {
                    it.phenomena.comfort?.rank == ComfortLevel.DISCOURAGED.rank
                },
                modelSignals = modelSignals,
                // This flag only controls the sun/moon icon and separates day from night.
                isDaylight = if (latitude != null && longitude != null) {
                    DaylightCalculator.isDaylight(
                        instant.plusSeconds(1800L), latitude, longitude, zone
                    )
                } else null,
                comfortEvidence = modelHour.models.flatMap { model ->
                    buildList {
                        val threshold = ComfortLevel.UNFAVORABLE.rank
                        model.temperature.takeIf { (it.comfort?.rank ?: 0) >= threshold }
                            ?.notes?.filter {
                                it.contains("Humidex calculé") ||
                                    it.contains("refroidissement éolien calculé")
                            }?.takeIf { it.isNotEmpty() }?.let {
                                add("Thermique — ${model.provider} : ${it.joinToString(" ")}")
                            }
                        model.rain.takeIf { (it.comfort?.rank ?: 0) >= threshold }
                            ?.notes?.filter {
                                it.startsWith("Intensité moyenne") ||
                                    it.startsWith("Pluie mesurable continue")
                            }?.takeIf { it.isNotEmpty() }?.let {
                                add("Pluie — ${model.provider} : ${it.joinToString(" ")}")
                            }
                        model.phenomena.takeIf { (it.comfort?.rank ?: 0) >= threshold }
                            ?.notes?.takeIf { it.isNotEmpty() }?.let {
                                add("Phénomène — ${model.provider} : ${it.joinToString(" ")}")
                            }
                    }
                }
            )
        }

        val windows = OutingAssessment.windows(assessedHours)
            .sortedWith(
                compareBy<OutingWindow> { it.advice.rank }
                    .thenByDescending { it.endExclusive.epochSecond - it.start.epochSecond }
                    .thenBy { it.start }
            )
            

        fun addWindowCards(sectionLabel: String?, selectedWindows: List<OutingWindow>) {
            if (selectedWindows.isEmpty()) return
            if (!sectionLabel.isNullOrBlank()) {
                container.addView(label(sectionLabel, 13f, ink, true).apply {
                    setPadding(0, dp(8), 0, dp(5))
                })
            }
            selectedWindows.forEach { window ->
                val relatedHours = window.hours.mapNotNull { modelHoursByInstant[it.validAt] }
                val comfort = relatedHours.mapNotNull { it.comfort }.maxByOrNull { it.rank }
                val risk = if (relatedHours.any { it.risk == null }) null
                    else relatedHours.mapNotNull { it.risk }.maxByOrNull { it.rank }
                val panel = card().apply {
                    elevation = 0f
                    background = GradientDrawable().apply {
                        setColor(surface)
                        cornerRadius = dp(16).toFloat()
                        setStroke(dp(1), dividerColor)
                    }
                }
                val periodIcon = when (window.hours.firstOrNull()?.isDaylight) {
                    true -> "☀️ "
                    false -> "🌙 "
                    null -> ""
                }
                panel.addView(title(
                    "${periodIcon}${formatDateTime(window.start, zone.id)} – ${formatDateTime(window.endExclusive, zone.id)}",
                    14f
                ).apply {
                    setTextColor(
                        if (window.advice.rank >= OutingAdvice.AVOID.rank) Color.rgb(166, 58, 70) else blue
                    )
                })
                val adviceColor = when (window.advice) {
                    OutingAdvice.FAVORABLE -> Color.rgb(24, 138, 111)
                    OutingAdvice.WITH_PRECAUTIONS -> Color.rgb(180, 130, 35)
                    OutingAdvice.AVOID -> Color.rgb(166, 58, 70)
                    OutingAdvice.NOT_EVALUABLE -> Color.rgb(105, 112, 124)
                }
                panel.addView(label(window.advice.label, 12f, Color.WHITE, true).apply {
                    background = rounded(adviceColor, 10)
                    setPadding(dp(9), dp(5), dp(9), dp(5))
                }.also {
                    it.layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                        topMargin = dp(3)
                        bottomMargin = dp(5)
                    }
                })
                panel.addView(label(
                    "Confort : ${comfort?.label ?: "Non évalué"}  |  Vigilance : ${risk?.label ?: "Non évalué"}",
                    11f, ink, true
                ))
                panel.addView(justifiedLabel(
                    OutingAssessment.explanation(window.hours, window.advice),
                    10f, muted
                ).apply { setPadding(0, dp(4), 0, dp(3)) })
                val whyDetails = label("", 10f, muted).apply {
                    text = buildOutingWhyDetails(window.hours, window.advice, departmentCode)
                    gravity = Gravity.START
                    textAlignment = View.TEXT_ALIGNMENT_GRAVITY
                    applyInterWordJustification()
                    visibility = android.view.View.GONE
                    setPadding(0, dp(3), 0, dp(2))
                }
                val whyToggle = label("Pourquoi ?  ▾", 10f, blue, true).apply {
                    setPadding(0, dp(4), 0, 0)
                    setOnClickListener {
                        val expanded = whyDetails.visibility != android.view.View.VISIBLE
                        whyDetails.visibility = if (expanded) android.view.View.VISIBLE else android.view.View.GONE
                        text = if (expanded) "Pourquoi ?  ▴" else "Pourquoi ?  ▾"
                    }
                }
                panel.addView(whyToggle)
                panel.addView(whyDetails)
                container.addView(panel, LinearLayout.LayoutParams(-1, -2).apply {
                    bottomMargin = dp(8)
                })
            }
        }

        val outingWindows = windows.filter {
            it.advice.rank in OutingAdvice.FAVORABLE.rank..OutingAdvice.WITH_PRECAUTIONS.rank
        }
        val discouragedWindows = windows.filter {
            it.advice.rank >= OutingAdvice.AVOID.rank && !it.isIsolatedHazard
        }
        val discouragedHours = windows.filter {
            it.advice.rank >= OutingAdvice.AVOID.rank && it.isIsolatedHazard
        }

        if (windows.isEmpty()) {
            val allHoursUnevaluable = assessedHours.isEmpty() ||
                assessedHours.all { OutingAssessment.evaluate(it) == OutingAdvice.NOT_EVALUABLE }
            val emptyMessage = when {
                allHoursUnevaluable ->
                    "Avis non évaluable : les données nécessaires sont indisponibles sur les heures examinées."
                else ->
                    "Aucun créneau d'au moins une heure n'a pu être évalué. L'absence de créneau proposé ne signifie pas qu'il est impossible de sortir."
            }
            val empty = card()
            empty.addView(justifiedLabel(emptyMessage, 11f, muted))
            container.addView(empty)
        } else {
            if (outingWindows.isNotEmpty()) {
                container.addView(sectionTitle("Plages de sortie"))
                addWindowCards(null, outingWindows)
            }
            if (discouragedWindows.isNotEmpty() || discouragedHours.isNotEmpty()) {
                if (discouragedWindows.isNotEmpty()) {
                    container.addView(sectionTitle("Plages déconseillées"))
                    addWindowCards(null, discouragedWindows)
                }
                if (discouragedHours.isNotEmpty()) {
                    container.addView(sectionTitle("Heures à éviter"))
                    addWindowCards(null, discouragedHours)
                }
            }
        }

        container.addView(justifiedLabel(
            "L'avis tient compte de la météo prévue et de la vigilance officielle. Une période est classée selon son heure la moins favorable.",
            10f, muted
        ).apply { setPadding(0, dp(8), 0, dp(12)) })
    }

    private fun maybeCheckForUpdates() {
        val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        val lastCheck = prefs.getLong("last_successful_update_check", 0L)
        // Une vérification automatique par semaine ; une vérification manuelle reste disponible dans À propos.
        if (System.currentTimeMillis() - lastCheck < 7L * 24L * 60L * 60L * 1000L) return
        checkForUpdates(automatic = true)
    }

    private fun checkForUpdates(automatic: Boolean = false) {
        if (!updateCheckInProgress.compareAndSet(false, true)) {
            if (!automatic) android.widget.Toast.makeText(this, "Une vérification est déjà en cours.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (!automatic) android.widget.Toast.makeText(this, "Recherche d'une nouvelle version…", android.widget.Toast.LENGTH_SHORT).show()
        worker.execute {
            try {
                val connection = (java.net.URL("https://api.github.com/repos/shenri52/MeteoVerif/releases/latest")
                    .openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 12000
                    readTimeout = 20000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "MeteoVerif-Android")
                }
                val latestRelease = try {
                    val code = connection.responseCode
                    if (code !in 200..299) throw IllegalStateException("GitHub : HTTP $code")
                    org.json.JSONObject(BoundedIo.readText(connection.inputStream, 2L * 1024L * 1024L))
                } finally {
                    connection.disconnect()
                }
                val tag = latestRelease.optString("tag_name")
                val assetList = latestRelease.optJSONArray("assets") ?: org.json.JSONArray()
                var apkUrl: String? = null
                var apkDigest: String? = null
                for (i in 0 until assetList.length()) {
                    val asset = assetList.optJSONObject(i) ?: continue
                    if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                        val candidate = asset.optString("browser_download_url")
                        apkUrl = candidate.takeIf { UpdateSecurity.isAllowedReleaseAssetUrl(it) }
                        val digest = asset.optString("digest")
                        apkDigest = digest.removePrefix("sha256:").takeIf {
                            digest.startsWith("sha256:") && it.matches(Regex("[0-9a-fA-F]{64}"))
                        }
                        if (apkUrl != null) break
                    }
                }
                if (apkUrl == null) throw IllegalStateException("Aucun APK n'est attaché à la dernière Release GitHub.")
                if (apkDigest == null) throw IllegalStateException("GitHub ne fournit pas d'empreinte SHA-256 exploitable pour cet APK.")
                // N'enregistrer la date qu'après une réponse GitHub exploitable : une panne réseau
                // ne doit pas repousser la prochaine tentative automatique d'une semaine.
                if (automatic) {
                    getSharedPreferences("meteo_preferences", MODE_PRIVATE).edit()
                        .putLong("last_successful_update_check", System.currentTimeMillis()).apply()
                }
                val current = packageManager.getPackageInfo(packageName, 0).versionName ?: "0.0.0"
                val newer = UpdateSecurity.isNewerVersion(current, tag)
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    if (!newer) {
                        if (!automatic) android.widget.Toast.makeText(this, "L'application est déjà à jour ($current).", android.widget.Toast.LENGTH_LONG).show()
                    } else {
                        AlertDialog.Builder(this)
                            .setTitle("Mise à jour disponible")
                            .setMessage("Version installée : $current\nNouvelle version : $tag\n\nTélécharger l'APK et lancer son installation ?")
                            .setNegativeButton("Plus tard", null)
                            .setPositiveButton("Télécharger") { _, _ -> downloadUpdate(apkUrl!!, apkDigest!!) }
                            .show()
                    }
                }
            } catch (error: Exception) {
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    if (automatic) {
                        android.widget.Toast.makeText(this, "Vérification des mises à jour impossible.", android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        AlertDialog.Builder(this).setTitle("Mise à jour indisponible")
                            .setMessage(error.message ?: "Impossible de vérifier les mises à jour.")
                            .setPositiveButton("Fermer", null).show()
                    }
                }
            } finally {
                updateCheckInProgress.set(false)
            }
        }
    }

    private fun downloadUpdate(url: String, expectedSha256: String) {
        try {
            val request = android.app.DownloadManager.Request(android.net.Uri.parse(url))
                .setTitle("MeteoVerif")
                .setDescription("Téléchargement de la mise à jour")
                .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(this, android.os.Environment.DIRECTORY_DOWNLOADS, "MeteoVerif-update.apk")
            val manager = getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
            val id = manager.enqueue(request)
            getSharedPreferences("meteo_preferences", MODE_PRIVATE).edit()
                .putLong("update_download_id", id)
                .putString("update_expected_sha256", expectedSha256).apply()
            android.widget.Toast.makeText(this, "Téléchargement lancé. Une notification indiquera la fin.", android.widget.Toast.LENGTH_LONG).show()
        } catch (error: Exception) {
            AlertDialog.Builder(this).setTitle("Téléchargement impossible")
                .setMessage(error.message ?: "Erreur lors du téléchargement.")
                .setPositiveButton("Fermer", null).show()
        }
    }

    private fun verifyDownloadedUpdate(
        apkFile: java.io.File,
        expectedSha256: String?,
        precomputedSha256: String? = null
    ): Boolean {
        if (!UpdateSecurity.isValidSha256(expectedSha256)) return false
        val fileDigest = precomputedSha256 ?: UpdateSecurity.sha256File(apkFile) ?: return false
        if (!UpdateSecurity.matchesSha256(fileDigest, expectedSha256)) return false

        val signatureFlags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archive = runCatching {
            packageManager.getPackageArchiveInfo(apkFile.absolutePath, signatureFlags)
        }.getOrNull() ?: return false
        if (archive.packageName != packageName) return false
        val installed = runCatching { packageManager.getPackageInfo(packageName, 0) }.getOrNull() ?: return false
        val installedVersionCode = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode else installed.versionCode.toLong()
        val downloadedVersionCode = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        if (!UpdateSecurity.isNewerVersionCode(installedVersionCode, downloadedVersionCode)) return false
        @Suppress("DEPRECATION")
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            archive.signingInfo?.apkContentsSigners
        } else {
            archive.signatures
        } ?: return false
        val expectedCertificate = "9c7db8b25984308c3b50898a3ac51d3aa4cacff375f9801b26890a52172c1757"
        return signatures.any { signature ->
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
            digest.joinToString("") { "%02x".format(it) } == expectedCertificate
        }
    }

    private fun cleanupInstalledUpdateDownload() {
        val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        val downloadId = prefs.getLong("update_download_id", -1L)
        if (downloadId < 0L) return
        val installed = runCatching { packageManager.getPackageInfo(packageName, 0) }.getOrNull() ?: return
        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
        val uri = manager.getUriForDownloadedFile(downloadId) ?: return
        val verificationFile = java.io.File(cacheDir, "MeteoVerif-update-cleanup.apk")
        val copied = runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                verificationFile.outputStream().use { output ->
                    BoundedIo.copy(input, output, 150L * 1024L * 1024L)
                }
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
        if (!copied) {
            runCatching { verificationFile.delete() }
            return
        }
        // La suppression du téléchargement n'est autorisée qu'après les mêmes contrôles
        // d'empreinte SHA-256 et de certificat que ceux appliqués avant l'installation.
        val trustedDownload = runCatching {
            verifyDownloadedUpdate(
                verificationFile,
                prefs.getString("update_expected_sha256", null)
            )
        }.getOrDefault(false)
        val signatureFlags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val downloaded = if (trustedDownload) runCatching {
            packageManager.getPackageArchiveInfo(verificationFile.absolutePath, signatureFlags)
        }.getOrNull() else null
        runCatching { verificationFile.delete() }

        // Après installation réussie et vérification cryptographique, supprimer le téléchargement.
        // Si l'installation a été annulée ou si la vérification échoue, le conserver.
        if (downloaded != null && downloaded.packageName == packageName &&
            downloaded.versionCode <= installed.versionCode) {
            manager.remove(downloadId)
            runCatching { java.io.File(cacheDir, "updates/MeteoVerif-update-install.apk").delete() }
            prefs.edit().remove("update_download_id").remove("pending_update_uri")
                .remove("update_permission_prompted").remove("update_expected_sha256")
                .remove("update_installer_launched").apply()
        }
    }
    private fun installPendingUpdateIfAllowed() {
        val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        if (prefs.getBoolean("update_installer_launched", false)) {
            // Returning from Android's installer may mean the user cancelled. Keep the
            // verified URI for a later retry, but do not immediately reopen the installer.
            prefs.edit().remove("update_installer_launched").apply()
            return
        }
        val pending = prefs.getString("pending_update_uri", null) ?: return
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            if (!prefs.getBoolean("update_permission_prompted", false)) {
                prefs.edit().putBoolean("update_permission_prompted", true).apply()
                AlertDialog.Builder(this)
                    .setTitle("Autoriser l'installation")
                    .setMessage("Android demande d'autoriser cette application à installer les mises à jour téléchargées depuis GitHub. Activez cette autorisation sur l'écran suivant, puis revenez dans l'application.")
                    .setPositiveButton("Ouvrir les paramètres") { _, _ ->
                        startActivity(android.content.Intent(
                            android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            android.net.Uri.parse("package:$packageName")
                        ))
                    }
                    .setNegativeButton("Plus tard", null).show()
            }
            return
        }
        try {
            val uri = android.net.Uri.parse(pending)
            require(uri.scheme == "content" && uri.authority == "$packageName.fileprovider") {
                "Le fichier d'installation vérifié n'est pas dans le fournisseur privé attendu."
            }
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            // Keep the verified URI until the installed version is confirmed on next startup.
            // If the user cancels, onResume skips one immediate retry and retains the URI.
            prefs.edit().putBoolean("update_installer_launched", true).apply()
        } catch (error: Exception) {
            AlertDialog.Builder(this).setTitle("Installation impossible")
                .setMessage(error.message ?: "Android n'a pas pu ouvrir le programme d'installation.")
                .setPositiveButton("Fermer", null).show()
        }
    }

    private fun showHelp() {
        val aboutScroll = ScrollView(this)
        val pageContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(28)) }
        aboutScroll.addView(pageContent)
        rootLayout.removeAllViews()
        rootLayout.addView(aboutScroll)
        val header = card().apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(10), dp(10), dp(10)) }
        header.addView(ImageView(this).apply { setImageResource(R.drawable.ic_brand_logo); scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = "Icône Météo 24h" }, LinearLayout.LayoutParams(dp(48), dp(44)))
        header.addView(title("Météo 24h", 15f).apply { setTextColor(blue); maxLines = 1 }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
        header.addView(TextView(this).apply { text = "‹"; textSize = 30f; setTextColor(blue); gravity = Gravity.CENTER; contentDescription = "Retour"; setOnClickListener { rootLayout.removeAllViews(); rootLayout.addView(mainScrollView) } }, LinearLayout.LayoutParams(dp(42), dp(44)))
        pageContent.addView(header, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(18) })
        pageContent.addView(label("À propos", 22f, ink, true).apply { setPadding(0, 0, 0, dp(12)) })
        pageContent.addView(label("Stockage et cache", 16f, ink, true))
        pageContent.addView(label(
            "Les prévisions sont conservées temporairement pour accélérer l'affichage et dépanner en cas de panne réseau : 20 minutes pour Open-Meteo, 1 heure pour Infoclimat et jusqu'à l'expiration autorisée par MET Norway (3 heures au maximum si aucune durée n'est fournie). Les caches sont automatiquement nettoyés. L'application ne conserve que les données de la commune actuellement sélectionnée : dès qu'une autre commune est choisie ou qu'une nouvelle position est utilisée, les caches météo et leurs indicateurs de repli sont supprimés. Si vous revenez à une ancienne commune, les données sont téléchargées à nouveau. Les données de vigilance sont limitées au département sélectionné, à aujourd'hui et demain, et sont supprimées lorsqu'elles dépassent six heures ou ne correspondent plus aux dates utiles. L'application ne constitue pas d'historique météo et ne conserve pas indéfiniment les anciennes prévisions.",
            12f, ink
        ).apply { setPadding(0, 0, 0, dp(12)) })


        val identity = card().apply { gravity = Gravity.CENTER_HORIZONTAL }
        identity.addView(ImageView(this).apply { setImageResource(R.drawable.ic_brand_logo); scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = "Logo Météo 24h" }, LinearLayout.LayoutParams(dp(92), dp(78)).apply { bottomMargin = dp(6) })
        identity.addView(label("Météo 24h", 18f, blue, true).apply { gravity = Gravity.CENTER })
        identity.addView(label("Compare six sources de prévisions météo sur 24 heures et présente une tendance sur 48 heures. Les horaires sont affichés en heure locale.", 13f, ink).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(4)) })
        pageContent.addView(identity, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        val privacy = card()
        privacy.addView(title("Confidentialité", 15f).apply { setTextColor(blue) })
        privacy.addView(label("Pour calculer les prévisions, les coordonnées de la ville choisie (ou de votre position si vous utilisez cette fonction) sont transmises aux services météo interrogés : Open-Meteo (AROME, ARPEGE, ICON et UKMO), Infoclimat et MET Norway. Ces services reçoivent également les informations techniques habituelles de connexion, notamment votre adresse IP. Aucune position n’est collectée en arrière-plan.", 12f, ink).apply {
            gravity = Gravity.START
            applyInterWordJustification()
        })
        pageContent.addView(privacy, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        val developer = card()
        developer.addView(label("Développement", 15f, blue, true))
        developer.addView(label("Samuel HENRI • développement IA", 12f, ink).apply { setPadding(0, dp(4), 0, dp(4)) })
        developer.addView(TextView(this).apply { text = "Dépôt GitHub : github.com/shenri52/MeteoVerif"; textSize = 12f; setTextColor(blue); setPadding(0, dp(4), 0, dp(4)); autoLinkMask = android.text.util.Linkify.WEB_URLS; linksClickable = true; setLinkTextColor(blue); movementMethod = android.text.method.LinkMovementMethod.getInstance(); setOnClickListener { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/shenri52/MeteoVerif"))) } })
        developer.addView(Button(this).apply { text = "Vérifier les mises à jour"; isAllCaps = false; textSize = 12f; setTextColor(Color.WHITE); background = rounded(blue, 12); minHeight = 0; minimumHeight = 0; setPadding(dp(8), 0, dp(8), 0); setOnClickListener { checkForUpdates() } }, LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(8) })
        pageContent.addView(developer, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })
        pageContent.addView(sectionTitle("Méthodologie des calculs"))
        val summaryMethod = card()
        summaryMethod.addView(title("Synthèses des prochaines 6, 12, 24 et 48 heures", 14f).apply { setTextColor(blue) })
        summaryMethod.addView(justifiedLabel(
            "Chaque carte présente les valeurs minimales et maximales disponibles dans son horizon : température, pluie, vent moyen sur 10 minutes de MET Norway, vent instantané des modèles Open-Meteo et rafales maximales. Les quatre cartes peuvent être ouvertes ou repliées séparément. La matrice « Prochaines 24 h par heure » reste limitée à 24 heures et est également repliable.\n\nPour la pluie, les cumuls affichés sont calculés à partir des quantités réellement représentées dans la matrice horaire, y compris les cumuls de trois heures d'Infoclimat positionnés au début de leur intervalle. Les écarts entre modèles ne sont comparés que lorsque les données portent sur le même instant ou le même intervalle valide. Le vent moyen de MET Norway reste distinct du vent instantané des autres modèles ; les définitions incompatibles ne sont pas mélangées. Les tirets indiquent qu'une donnée ou une comparaison n'est pas disponible.",
            11f, ink
        ).apply { setPadding(0, dp(6), 0, 0) })
        pageContent.addView(summaryMethod, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })

        val comfortRiskMethod = card()
        comfortRiskMethod.addView(title("Confort et vigilance officielle : méthode d’évaluation", 14f).apply { setTextColor(blue) })
        comfortRiskMethod.addView(justifiedLabel(
            "Le confort est évalué à partir des prévisions horaires disponibles : vent, rafales, chaleur ou froid ressentis, pluie et phénomènes signalés. MeteoVerif retient les conditions de confort les moins favorables, sans moyenne qui effacerait un signal défavorable crédible. Les explications affichées sont générées à partir des facteurs qui ont réellement contribué au classement.\n\nLa vigilance départementale officielle Météo-France est affichée telle quelle : vert, jaune, orange ou rouge. Elle n'est jamais recalculée à partir des modèles. Le niveau départemental correspond au niveau officiel maximal pour la date concernée. Sous les boutons de vigilance, les phénomènes officiels non verts (jaune, orange ou rouge) sont présentés en deux colonnes : aujourd'hui à gauche, demain à droite, directement sous le bouton et sans répéter le libellé du jour déjà indiqué au-dessus. Chaque phénomène conserve son propre niveau ; un département peut donc présenter plusieurs phénomènes de couleurs différentes. Si un libellé est inconnu ou si l'extraction est incomplète, le détail des phénomènes est déclaré indisponible plutôt que présenté partiellement. Les niveaux et les détails valides sont mis en cache au maximum six heures pour le même département et la même date ; en l'absence de détail pour un niveau non vert, l'application retente la lecture du bulletin au bout de deux minutes.\n\nDans les avis de sortie, « Confort » et « Vigilance » restent affichés côte à côte : la vigilance correspond au niveau officiel départemental le plus élevé. Le détail des phénomènes et de leur niveau propre apparaît en complément uniquement dans « Pourquoi ? ». Aucun risque numérique indépendant n'est calculé à partir des modèles.",
            11f, ink
        ).apply { setPadding(0, dp(6), 0, 0) })
        pageContent.addView(comfortRiskMethod, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })

        val slotsMethod = card()
        slotsMethod.addView(title("Avis de sortie et créneaux", 14f).apply { setTextColor(blue) })
        slotsMethod.addView(justifiedLabel(
            "L'avis de sortie est associé à chaque période continue d'au moins une heure, de jour comme de nuit. Il combine le confort, la vigilance officielle et les signaux de pluie, de vent, de température et les phénomènes dangereux. Les avis sont : Bonne sortie, Avec précautions, À éviter et Avis non évaluable.\n\nLe vote horaire utilise quatre familles indépendantes : Météo-France (AROME/ARPEGE), ECMWF (MET Norway), DWD (ICON) et UKMO. Infoclimat/GFS n'apporte pas de vote horaire, car ses cumuls portent sur trois heures ; ils ne sont jamais répartis artificiellement en cumuls horaires. Au moins deux familles doivent fournir les données nécessaires pour les signaux de pluie, de vent et de température, avec une couverture suffisante du confort thermique.\n\nUne intensité de pluie connue d'au moins 0,3 mm/h dans une famille peut imposer des précautions. Si l'intensité manque, le signal de pluie fourni par la source est conservé ; une intensité connue inférieure à 0,3 mm/h ne dégrade pas à elle seule le classement. Un cumul supérieur à 1 mm dans une famille sur la période regroupée peut également faire passer une période autrement favorable en « Avec précautions ». Les cumuls Infoclimat restent associés à leur intervalle réel.\n\nUn vent maximal toutes sources confondues supérieur à 28 km/h, un confort défavorable ou un niveau thermique défavorable peut aussi imposer des précautions. Une vigilance jaune impose « Avec précautions ». Une vigilance orange ou rouge conduit à « À éviter ». Une forte pluie d'au moins 2,5 mm/h prévue par au moins deux familles, un phénomène dangereux identifié, un niveau thermique maximal ou une rafale d'au moins 100 km/h conduit également à « À éviter », même si la vigilance officielle est indisponible.\n\nLes créneaux sont évalués sur 24 h, de jour comme de nuit. Les pictogrammes indiquent uniquement le moment de la journée et ne modifient pas l'avis météo. Chaque heure utilise le bulletin officiel correspondant à sa propre date ; le bulletin d'aujourd'hui n'est jamais prolongé automatiquement au lendemain. Si la vigilance est indisponible, l'avis ordinaire reste non évaluable ; les signaux explicites de danger restent néanmoins affichés.",
            11f, ink
        ).apply { setPadding(0, dp(6), 0, 0) })
        slotsMethod.addView(justifiedLabel(
            "Ces évaluations automatiques sont indicatives. Elles ne remplacent ni les prévisions détaillées, ni les consignes officielles, ni le jugement des autorités.",
            10f, muted
        ).apply { setPadding(0, dp(8), 0, 0) })
        pageContent.addView(slotsMethod, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        pageContent.addView(sectionTitle("Fournisseurs météo et licences"))
        val sourceTitle = TextView(this).apply { textSize = 14f; setTextColor(blue); setTypeface(null, Typeface.BOLD); setPadding(0, dp(8), 0, dp(4)) }
        val sourceDescription = TextView(this).apply {
            textSize = 12f
            setTextColor(ink)
            setPadding(0, 0, 0, dp(8))
            gravity = Gravity.START
            textAlignment = View.TEXT_ALIGNMENT_GRAVITY
            applyInterWordJustification()
            setHorizontallyScrolling(false)
            maxLines = Int.MAX_VALUE
            // Les paragraphes ne contiennent plus d'URL longues : les liens sont affichés séparément.
            applySimpleBreakStrategy()
        }
        val sourceLinks = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sourcePanel = card()
        val sourceButtons = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sourcePanel.addView(sourceButtons); sourcePanel.addView(sourceTitle); sourcePanel.addView(sourceDescription); sourcePanel.addView(sourceLinks)
        pageContent.addView(sourcePanel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        val sourceModelButtons = mutableListOf<Pair<Button, String>>()
        val sourceRows = listOf(
            listOf(
                "Météo-France" to "Modèle AROME France HD de Météo-France, distribué par Open-Meteo. Aucune clé ni aucun compte à créer. AROME est le modèle français à haute résolution.\n\nAttribution : modèle Météo-France, distribution Open-Meteo. Les données de prévision de l'API Open-Meteo sont sous licence CC BY 4.0 : créditer Open-Meteo, ajouter un lien vers la licence et signaler les modifications.",
                "ICON" to "Modèle ICON du service météorologique allemand (DWD), distribué par Open-Meteo. Aucune clé ni aucun compte à créer.\n\nCe modèle apporte une comparaison indépendante d'AROME et d'ECMWF. Attribution : DWD et Open-Meteo. Les données de l'API sont sous licence CC BY 4.0 ; crédit et lien vers la licence requis."
            ),
            listOf(
                "ARPEGE Europe" to "Modèle ARPEGE Europe de Météo-France, distribué par Open-Meteo. Résolution d'environ 11 km, prévisions horaires jusqu'à 4 jours et actualisation toutes les 6 heures. Il complète AROME HD (environ 1,5 km) par une vision à échelle européenne. Aucune clé ni aucun compte à créer.\n\nAttribution : Météo-France et Open-Meteo. Données sous licence CC BY 4.0 : créditer Open-Meteo, ajouter un lien vers la licence et signaler les modifications.",
                "Infoclimat" to "Prévisions du modèle GFS diffusées par Infoclimat. Aucune clé à saisir : l'application adapte automatiquement les coordonnées à la ville choisie.\n\nLes précipitations sont fournies sous forme de cumuls sur 3 heures, horodatés à la fin de chaque intervalle. Ils ne sont pas directement comparables aux cumuls horaires des autres modèles.\n\nConditions d'accès : usage raisonnable et non commercial, moins de 5 000 requêtes par 24 h et moins d'une requête par seconde. L'application limite les appels, conserve les réponses en cache et identifie Infoclimat comme fournisseur des prévisions."
            ),
            listOf(
                "MET Norway" to "Prévisions du service météorologique MET Norway. Pour la France, elles reposent notamment sur le modèle global ECMWF HRES.\n\nConditions : données ouvertes sous CC BY 4.0 et NLOD 2.0. Afficher « Données de MET Norway » avec un lien vers la source et la licence. Chaque requête doit identifier l'application et fournir un moyen de contact dans le User-Agent. Respecter les en-têtes de cache (Expires), ne pas répéter une requête avant son expiration et limiter les appels ; pour Locationforecast hors pays nordiques, attendre au moins 3 heures entre deux demandes identiques. L'application utilise un cache local et un User-Agent identifiant le dépôt public. Confidentialité : MET Norway recommande un proxy pour masquer l'adresse IP et les coordonnées. Sa FAQ autorise l'accès direct pour un trafic modéré ; l'application personnelle l'utilise à faible volume, sans appels en arrière-plan.",
                "UKMO · Met Office" to "Prévisions du modèle global du Met Office britannique (UKMO), résolution d'environ 10 km, couverture mondiale et échéance jusqu'à 7 jours. Données distribuées par Open-Meteo, sans clé personnelle.\n\nAttention : les données ouvertes UKMO ont environ 4 heures de retard et le modèle est actualisé toutes les 6 heures.\n\nAttribution : UK Met Office et Open-Meteo. Licence CC BY-SA 4.0 : les données UKMO et les produits qui en sont dérivés doivent être redistribués sous cette licence ou une licence compatible (partage à l'identique). L'API gratuite Open-Meteo est réservée à l'usage non commercial ; limites de 10 000 appels/jour, 5 000/heure et 600/minute."
            ),
        )
        val sourceLinkTargets = mapOf(
            "Météo-France" to listOf(
                "Licence CC BY 4.0" to "https://creativecommons.org/licenses/by/4.0/",
                "Documentation Open-Meteo" to "https://open-meteo.com/en/docs/meteofrance-api"
            ),
            "ICON" to listOf(
                "Licence CC BY 4.0" to "https://creativecommons.org/licenses/by/4.0/",
                "Documentation Open-Meteo" to "https://open-meteo.com/en/docs"
            ),
            "ARPEGE Europe" to listOf(
                "Licence CC BY 4.0" to "https://creativecommons.org/licenses/by/4.0/",
                "Documentation Open-Meteo" to "https://open-meteo.com/en/docs/meteofrance-api"
            ),
            "Infoclimat" to listOf(
                "API et conditions d'utilisation Infoclimat" to "https://www.infoclimat.fr/api-previsions-meteo.html"
            ),
            "MET Norway" to listOf(
                "Licence MET Norway" to "https://api.met.no/doc/License",
                "Conditions d'utilisation MET Norway" to "https://api.met.no/doc/TermsOfService"
            ),
            "UKMO · Met Office" to listOf(
                "Licence CC BY-SA 4.0" to "https://creativecommons.org/licenses/by-sa/4.0/",
                "Documentation Open-Meteo" to "https://open-meteo.com/en/docs/ukmo-api"
            )
        )
        fun selectSource(selectedName: String) {
            sourceModelButtons.forEach { (button, name) ->
                val active = name == selectedName
                button.backgroundTintList = null
                button.background = GradientDrawable().apply {
                    setColor(if (active) blue else surfaceAlt)
                    cornerRadius = dp(9).toFloat()
                    setStroke(dp(1), if (active) blue else chartAxisColor)
                }
                button.setTextColor(if (active) Color.WHITE else blue)
                button.isSelected = active
                button.stateListAnimator = null
            }
        }
        fun displaySource(name: String, description: String) {
            sourceTitle.text = name
            sourceDescription.text = description
            sourceLinks.removeAllViews()
            sourceLinkTargets[name].orEmpty().forEach { (caption, url) ->
                sourceLinks.addView(TextView(this).apply {
                    text = caption
                    textSize = 11f
                    setTextColor(blue)
                    paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
                    setPadding(0, dp(3), 0, dp(3))
                    isClickable = true
                    setOnClickListener {
                        runCatching {
                            startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                        }.onFailure {
                            android.widget.Toast.makeText(this@MainActivity, "Impossible d'ouvrir ce lien.", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }, LinearLayout.LayoutParams(-1, -2))
            }
            selectSource(name)
        }
        sourceRows.forEach { row ->
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.forEachIndexed { index, (name, description) ->
                val modelButton = Button(this).apply {
                    text = name
                    isAllCaps = false
                    textSize = 10f
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    minHeight = 0
                    minimumHeight = 0
                    minWidth = 0
                    minimumWidth = 0
                    setPadding(dp(4), 0, dp(4), 0)
                    setOnClickListener { displaySource(name, description) }
                }
                sourceModelButtons.add(modelButton to name)
                line.addView(modelButton, LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                    if (index == 0) rightMargin = dp(3) else leftMargin = dp(3)
                })
            }
            sourceButtons.addView(line, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(5) })
        }
        displaySource(sourceRows.first().first().first, sourceRows.first().first().second)

        pageContent.addView(sectionTitle("Modèles et sources écartés"))
        val excludedModels = card()
        fun excludedDescription(value: String) = justifiedLabel(value, 12f, ink).apply {
            setHorizontallyScrolling(false)
            maxLines = Int.MAX_VALUE
            applySimpleBreakStrategy()
        }
        excludedModels.addView(label("Abandonnés", 13f, blue, true).apply { setPadding(0, dp(2), 0, dp(3)) })
        excludedModels.addView(excludedDescription(
            "• Plein Champ — aucune API publique documentée utilisable gratuitement identifiée ; les données passent par Meteomatics, avec accès professionnel et conditions tarifaires.\n\n" +
            "• Météociel — aucune API officielle publique identifiée ; l'intégration envisagée reposait sur une extraction HTML non officielle, fragile et dépendante d'un projet communautaire.\n\n" +
            "• AROME France 15 min (standard) — tests Open-Meteo répétés avec température et précipitations à null, y compris sur les échéances passées ; seul le vent était partiellement renseigné. Les données ne permettaient pas une comparaison complète."
        ).apply { setPadding(0, 0, 0, dp(6)) })
        excludedModels.addView(label("Variante non retenue", 13f, blue, true).apply { setPadding(0, dp(6), 0, dp(3)) })
        excludedModels.addView(excludedDescription(
            "• AROME France HD à pas de 15 minutes — variante plus fine, mais sans vent à 10 m. Elle ne permettait donc pas de comparer ensemble température, précipitations et vent."
        ))
        excludedModels.addView(label("Modèles étudiés mais non retenus", 13f, blue, true).apply { setPadding(0, dp(10), 0, dp(3)) })
        excludedModels.addView(excludedDescription(
            "• ICON-D2 — modèle régional à haute résolution (environ 2,1 km), avec des prévisions horaires jusqu'à 48 h. Il avait été jugé le plus intéressant des deux pour une éventuelle étude locale des meilleurs créneaux, mais son apport et sa couverture effective sur Jonchery / le Grand Est devaient encore être vérifiés. Décision prise : ne pas l'intégrer à l'application. À distinguer du modèle ICON Europe (DWD) déjà présent, qui n'est pas ICON-D2.\n\n" +
            "• ECMWF AIFS — modèle mondial d'environ 28 km, avec une échéance pouvant aller jusqu'à 15 jours. Il est davantage adapté aux tendances à moyen terme qu'à la comparaison locale heure par heure recherchée dans MeteoVerif. Décision prise : ne pas l'intégrer à l'application."
        ))
        pageContent.addView(excludedModels, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(0) })
    }

    private fun toggleCitySearch() {
        searchVisible = !searchVisible
        searchPanel.visibility = if (searchVisible) View.VISIBLE else View.GONE
        if (searchVisible) cityInput.requestFocus()
    }

    private fun searchCities() {
        val query = cityInput.text.toString().trim()
        searchResults.removeAllViews()
        if (query.length < 2) { searchStatus.text = "Saisissez au moins deux caractères."; return }
        searchStatus.text = "Recherche en cours…"
        worker.execute {
            try {
                val matches = CitySearchClient.search(query)
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    searchResults.removeAllViews()
                    if (matches.isEmpty()) searchStatus.text = "Aucune ville trouvée en France."
                    else {
                        searchStatus.text = "Choisissez une commune :"
                        matches.forEach { city ->
                            val item = TextView(this).apply {
                                text = city.displayName(); textSize = 14f; setTextColor(ink)
                                setPadding(dp(13), dp(12), dp(13), dp(12))
                                background = rounded(surface, 10); isClickable = true
                                setOnClickListener { selectCity(city) }
                            }
                            searchResults.addView(item, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
                        }
                    }
                }
            } catch (error: Exception) {
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    searchStatus.text = "Recherche impossible : ${error.message ?: "erreur réseau"}"
                }
            }
        }
    }

    /**
     * The app follows one selected commune, not a collection of saved locations.
     * On a real location change, discard every provider forecast and its fallback
     * status. Returning to a previous commune will fetch fresh data again.
     */
    private fun clearWeatherCachesForLocationChange(newLatitude: Double, newLongitude: Double) {
        val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        val oldLatitude = prefs.getString("latitude", null)?.toDoubleOrNull()
        val oldLongitude = prefs.getString("longitude", null)?.toDoubleOrNull()
        val unchanged = oldLatitude != null && oldLongitude != null &&
            kotlin.math.abs(oldLatitude - newLatitude) < 0.00005 &&
            kotlin.math.abs(oldLongitude - newLongitude) < 0.00005
        if (unchanged) return

        listOf("open_meteo_cache", "infoclimat_cache", "met_norway_cache", "forecast_cache_status")
            .forEach { cacheName ->
                getSharedPreferences(cacheName, MODE_PRIVATE).edit().clear().apply()
            }
    }

    private fun selectCity(city: CityLocation) {
        clearWeatherCachesForLocationChange(city.latitude, city.longitude)
        getSharedPreferences("meteo_preferences", MODE_PRIVATE).edit()
            .putString("city", city.displayName()).putLong("geonames_id", city.id)
            .putString("latitude", city.latitude.toString()).putString("longitude", city.longitude.toString())
            .putString("timezone", city.timezone).putString("country", city.country)
            .remove("vigilance_department_code").remove("vigilance_department_name")
            .remove("vigilance_department_page_slug").apply()
        selectedCity.text = city.displayName()
        cityInput.setText(city.name)
        cityInput.clearFocus()
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(cityInput.windowToken, 0)
        searchStatus.text = "Ville enregistrée."
        searchResults.removeAllViews()
        searchVisible = false
        searchPanel.visibility = View.GONE
        renderOfficialVigilanceCard()
        if (outingsContainer.visibility == View.VISIBLE) renderOutingAdviceContent()
        refreshWeather(forceRefresh = true)
    }

    private fun loadForecastSource(
        emptyMessage: String,
        staleCheck: () -> Boolean = { false },
        loader: () -> List<ForecastCardData>
    ): Pair<List<ForecastCardData>, String> = try {
        val forecasts = loader()
        val status = when {
            forecasts.isEmpty() -> emptyMessage
            staleCheck() -> "Prévisions en cache utilisées après échec de l'actualisation."
            else -> ""
        }
        forecasts to status
    } catch (error: Exception) {
        emptyList<ForecastCardData>() to "Source indisponible : ${error.message ?: "erreur réseau"}"
    }

    /** Shared conversion for the four Open-Meteo model endpoints. */
    private fun loadOpenMeteoSource(
        latitude: Double,
        longitude: Double,
        timezone: String,
        model: String,
        forceRefresh: Boolean
    ): List<ForecastCardData> =
        OpenMeteoClient.fetchCached(this, latitude, longitude, timezone, model, forceRefresh)
            .hourly.map {
                ForecastCardData(
                    it.time, it.temperature, it.humidityPercent, it.windKmh,
                    it.precipitationMm, it.precipitationProbability, it.feelsLike,
                    it.weatherCode?.let { code -> OpenMeteoClient.description(code) },
                    it.validAt.toString(), it.gustKmh, it.validAt.toString(),
                    it.validAt.minusSeconds(3600).toString()
                )
            }

    private fun refreshWeather(forceRefresh: Boolean = false) {
        if (refreshInProgress) return
        val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        latestForecastRefreshAt = prefs.getLong("forecast_last_refresh_completed_at", 0L).takeIf { it > 0L }
        val latitude = prefs.getString("latitude", null)?.toDoubleOrNull()
        val longitude = prefs.getString("longitude", null)?.toDoubleOrNull()
        val timezone = prefs.getString("timezone", "Europe/Paris") ?: "Europe/Paris"
        val requestedCity = prefs.getString("city", null)
        if (latitude == null || longitude == null) {
            weatherStatus.text = "Choisissez d’abord une ville avec la loupe."
            return
        }
        refreshInProgress = true
        refreshButton.isEnabled = false
        refreshButton.text = "Actualisation…"
        weatherStatus.visibility = View.VISIBLE
        weatherStatus.text = "Mise à jour des prévisions…"
        providersContainer.removeAllViews()
        worker.execute {
            val periodStart = java.time.ZonedDateTime.now(SafeTimeZone.from(timezone))
                .withMinute(0).withSecond(0).withNano(0).toInstant()
            val detailPeriodEnd = periodStart.plusSeconds(24 * 3600L)
            val periodEnd = periodStart.plusSeconds(48 * 3600L)

            // Six independent requests run concurrently. A failed provider keeps its own
            // status and cannot prevent the other providers from returning usable data.
            val sourceExecutor = Executors.newFixedThreadPool(6)
            val sourceResults = try {
                val infoclimatTask = sourceExecutor.submit<Pair<List<ForecastCardData>, String>> {
                    loadForecastSource(
                        "Aucune échéance exploitable.",
                        staleCheck = { InfoclimatClient.isUsingCacheAfterFailure(this, latitude, longitude) }
                    ) {
                        InfoclimatClient.fetchCached(this, latitude, longitude, forceRefresh)
                            .filter {
                                !it.validAt.isBefore(periodStart) &&
                                    !it.validAt.isAfter(periodEnd.plusSeconds(3 * 3600L))
                            }
                            .map {
                                ForecastCardData(
                                    formatHour(it.validAt, timezone), it.temperatureC,
                                    it.humidityPercent, it.windKmh, it.precipitationMm,
                                    null, null, "Cumul de pluie sur 3 h",
                                    it.validAt.toString(), null, it.validAt.toString(),
                                    it.validAt.minusSeconds(10800).toString(),
                                    precipitationDisplayAtStart = true
                                )
                            }
                    }
                }
                val aromeTask = sourceExecutor.submit<Pair<List<ForecastCardData>, String>> {
                    loadForecastSource(
                        "Aucune échéance horaire disponible.",
                        staleCheck = {
                            OpenMeteoClient.isUsingCacheAfterFailure(
                                this, latitude, longitude, timezone, "meteofrance_arome_france_hd"
                            )
                        }
                    ) {
                        loadOpenMeteoSource(
                            latitude, longitude, timezone,
                            "meteofrance_arome_france_hd", forceRefresh
                        )
                    }
                }
                val arpegeTask = sourceExecutor.submit<Pair<List<ForecastCardData>, String>> {
                    loadForecastSource(
                        "Aucune échéance horaire disponible.",
                        staleCheck = {
                            OpenMeteoClient.isUsingCacheAfterFailure(
                                this, latitude, longitude, timezone, "meteofrance_arpege_europe"
                            )
                        }
                    ) {
                        loadOpenMeteoSource(
                            latitude, longitude, timezone,
                            "meteofrance_arpege_europe", forceRefresh
                        )
                    }
                }
                val iconTask = sourceExecutor.submit<Pair<List<ForecastCardData>, String>> {
                    loadForecastSource(
                        "Aucune échéance horaire disponible.",
                        staleCheck = {
                            OpenMeteoClient.isUsingCacheAfterFailure(
                                this, latitude, longitude, timezone, "icon_eu"
                            )
                        }
                    ) {
                        loadOpenMeteoSource(latitude, longitude, timezone, "icon_eu", forceRefresh)
                    }
                }
                val ukmoTask = sourceExecutor.submit<Pair<List<ForecastCardData>, String>> {
                    loadForecastSource(
                        "Aucune échéance horaire disponible.",
                        staleCheck = {
                            OpenMeteoClient.isUsingCacheAfterFailure(
                                this, latitude, longitude, timezone, "ukmo_global_deterministic_10km"
                            )
                        }
                    ) {
                        loadOpenMeteoSource(
                            latitude, longitude, timezone,
                            "ukmo_global_deterministic_10km", forceRefresh
                        )
                    }
                }
                val metNorwayTask = sourceExecutor.submit<Pair<List<ForecastCardData>, String>> {
                    loadForecastSource(
                        "Aucune échéance exploitable.",
                        staleCheck = { MetNorwayClient.isUsingCacheAfterFailure(this, latitude, longitude) }
                    ) {
                        MetNorwayClient.fetchCached(this, latitude, longitude, forceRefresh)
                            .hourly
                            .filter {
                                !it.validAt.isBefore(periodStart) &&
                                    it.validAt.isBefore(periodEnd.plusSeconds(3 * 3600L))
                            }
                            .map {
                                ForecastCardData(
                                    formatHour(it.validAt, timezone), it.temperatureC,
                                    it.humidityPercent?.roundToInt(), it.windKmh,
                                    it.precipitationMm, null, null, metNorwayDescription(it.symbolCode),
                                    it.validAt.toString(), it.gustKmh,
                                    it.validAt.plusSeconds(3600).toString(), it.validAt.toString(),
                                    precipitationDisplayAtStart = true
                                )
                            }
                    }
                }
                listOf(
                    infoclimatTask.get(), aromeTask.get(), arpegeTask.get(),
                    iconTask.get(), ukmoTask.get(), metNorwayTask.get()
                )
            } finally {
                sourceExecutor.shutdown()
            }

            val (infoclimatForecasts, infoclimatStatus) = sourceResults[0]
            val (aromeForecasts, aromeStatus) = sourceResults[1]
            val (arpegeForecasts, arpegeStatus) = sourceResults[2]
            val (iconForecasts, iconStatus) = sourceResults[3]
            val (ukmoForecasts, ukmoStatus) = sourceResults[4]
            val (metNorwayForecasts, metNorwayStatus) = sourceResults[5]
            latestForecastStaleSources = listOf(
                "Infoclimat" to infoclimatStatus,
                "Météo-France" to aromeStatus,
                "ARPEGE" to arpegeStatus,
                "ICON" to iconStatus,
                "UKMO" to ukmoStatus,
                "MET Norway" to metNorwayStatus
            ).filter { (_, status) -> status.startsWith("Prévisions en cache utilisées") }
                .map { it.first }

            // Les comparaisons utilisent l'instant exact, pas seulement HH:mm :
            // cela évite de confondre deux échéances de dates différentes.
            val allInstants = (infoclimatForecasts + aromeForecasts + arpegeForecasts +
                iconForecasts + ukmoForecasts + metNorwayForecasts)
                .mapNotNull { forecast -> forecast.slotInstant }
                .distinct()
                .sorted()

            fun align(
                forecasts: List<ForecastCardData>,
                instants: List<Instant> = allInstants
            ): List<ForecastCardData> {
                val byInstant = forecasts.associateBy { it.slotKey }
                return instants.map { instant ->
                    val label = formatHour(instant, timezone)
                    byInstant[instant.toString()]
                        ?: ForecastCardData(label, null, null, null, null, null, null, null, instant.toString())
                }
            }

            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                val currentPrefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
                val cityChanged = currentPrefs.getString("city", null) != requestedCity ||
                    currentPrefs.getString("latitude", null)?.toDoubleOrNull() != latitude ||
                    currentPrefs.getString("longitude", null)?.toDoubleOrNull() != longitude ||
                    (currentPrefs.getString("timezone", "Europe/Paris") ?: "Europe/Paris") != timezone
                if (cityChanged) {
                    // Discard the old city result and refresh the currently selected city.
                    refreshInProgress = false
                    refreshWeather(forceRefresh = true)
                    return@post
                }
                providerHourScrolls.clear()
                val arome = align(aromeForecasts)
                val arpege = align(arpegeForecasts)
                val icon = align(iconForecasts)
                val info = align(infoclimatForecasts)
                val met = align(metNorwayForecasts)
                val ukmo = align(ukmoForecasts)
                val detailInstants = allInstants.filter {
                    !it.isBefore(periodStart) && it.isBefore(detailPeriodEnd)
                }
                val aromeDetail = align(aromeForecasts, detailInstants)
                val arpegeDetail = align(arpegeForecasts, detailInstants)
                val iconDetail = align(iconForecasts, detailInstants)
                val infoDetail = align(infoclimatForecasts, detailInstants)
                val metDetail = align(metNorwayForecasts, detailInstants)
                val ukmoDetail = align(ukmoForecasts, detailInstants)
                latestForecastRefreshAt = System.currentTimeMillis()
                currentPrefs.edit().putLong("forecast_last_refresh_completed_at", latestForecastRefreshAt!!).apply()
                val comparisonSources = listOf(
                    "Météo-France" to arome,
                    "ARPEGE" to arpege,
                    "DWD / ICON EU" to icon,
                    "Infoclimat" to info,
                    "UKMO Global" to ukmo,
                    "MET Norway" to met
                )
                latestForecastSources = comparisonSources
                renderComparison(periodStart, comparisonSources)
                if (outingsContainer.visibility == View.VISIBLE) renderOutingAdviceContent()
                renderProviderGrid(
                    listOf(
                        ProviderSection(
                            "Météo-France", "AROME HD · Open-Meteo",
                            aromeDetail, aromeStatus
                        ),
                        ProviderSection(
                            "ARPEGE Europe", "Modèle Météo-France · 11 km · Open-Meteo",
                            arpegeDetail, arpegeStatus
                        ),
                        ProviderSection(
                            "ICON", "Modèle DWD · Open-Meteo",
                            iconDetail, iconStatus
                        ),
                        ProviderSection(
                            "Infoclimat", "GFS · cumuls de pluie sur 3 h",
                            infoDetail, infoclimatStatus
                        ),
                        ProviderSection(
                            "UKMO · Met Office", "Modèle global 10 km · retard ~4 h",
                            ukmoDetail, ukmoStatus
                        ),
                        ProviderSection(
                            "MET Norway", "Modèle global ECMWF HRES",
                            metDetail, metNorwayStatus
                        )
                    )
                )
                weatherStatus.text =
                    if (allInstants.isEmpty()) "Aucune échéance horaire reçue" else ""
                weatherStatus.visibility = if (allInstants.isEmpty()) View.VISIBLE else View.GONE
                refreshInProgress = false
                refreshButton.isEnabled = true
                refreshButton.text = "Actualiser"
            }
        }
    }

    private fun renderProviderGrid(items: List<ProviderSection>) {
        providersContainer.removeAllViews()
        items.forEach { item ->
            providersContainer.addView(providerCard(item), LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(10)
            })
        }
    }

    private fun providerCard(item: ProviderSection): LinearLayout {
        val section = card().apply { setPadding(dp(8), dp(10), dp(8), dp(10)) }
        val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        val preferenceKey = "details_expanded_" +
            item.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_")
        var expanded = prefs.getBoolean(preferenceKey, true)

        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
        }
        heading.addView(title(item.name, 13f), LinearLayout.LayoutParams(0, -2, 1f))
        val chevron = label(if (expanded) "▾" else "▸", 20f, blue, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), 0, dp(2), 0)
        }
        heading.addView(chevron, LinearLayout.LayoutParams(dp(30), dp(34)))
        section.addView(heading, LinearLayout.LayoutParams(-1, -2))

        val detailsContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (expanded) View.VISIBLE else View.GONE
        }
        if (item.subtitle.isNotBlank()) detailsContent.addView(label(item.subtitle, 10f, muted).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        if (item.status.isNotBlank()) detailsContent.addView(label(item.status, 10f, muted))
        if (item.forecasts.isEmpty()) {
            detailsContent.addView(label("Aucune donnée horaire.", 11f, muted))
        } else {
            val horizontal = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                clipToPadding = false
                setOnScrollChangeListener { view: View, scrollX: Int, _: Int, _: Int, _: Int ->
                    providerHourScrolls.forEach { other ->
                        if (other !== view && other.scrollX != scrollX) other.scrollTo(scrollX, 0)
                    }
                }
            }
            providerHourScrolls.add(horizontal)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            item.forecasts.forEach { forecast ->
                row.addView(hourCard(forecast, compact = true),
                    LinearLayout.LayoutParams(dp(116), dp(156)).apply { rightMargin = dp(5) })
            }
            horizontal.addView(row)
            detailsContent.addView(horizontal)
        }
        section.addView(detailsContent, LinearLayout.LayoutParams(-1, -2))
        heading.setOnClickListener {
            expanded = !expanded
            detailsContent.visibility = if (expanded) View.VISIBLE else View.GONE
            chevron.text = if (expanded) "▾" else "▸"
            heading.contentDescription = "${item.name}, ${if (expanded) "section ouverte" else "section repliée"}"
            prefs.edit().putBoolean(preferenceKey, expanded).apply()
        }
        heading.contentDescription = "${item.name}, ${if (expanded) "section ouverte" else "section repliée"}"
        return section
    }
    private fun hourCard(data: ForecastCardData, compact: Boolean = false): LinearLayout {
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(if (compact) 7 else 10), dp(if (compact) 8 else 12), dp(if (compact) 7 else 10), dp(if (compact) 8 else 12))
            background = rounded(surfaceAlt, 12)
        }
        val timeAndTemperature = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        timeAndTemperature.addView(label(data.time, 12f, blue, true), LinearLayout.LayoutParams(0, -2, 1f))
        timeAndTemperature.addView(title(data.temperature?.let { String.format(Locale.FRANCE, "%.1f°", it) } ?: "—", if (compact) 19f else 22f).apply { gravity = Gravity.END })
        item.addView(timeAndTemperature, LinearLayout.LayoutParams(-1, -2))
        if (!compact) item.addView(label("Ressenti : ${data.feelsLike?.let { String.format(Locale.FRANCE, "%.1f°", it) } ?: "—"}", 10f, muted))
        item.addView(label("Humidité : ${data.humidityPercent?.let { "$it %" } ?: "—"}", 9f, ink))
        item.addView(label("Vent : ${data.windKmh?.let { String.format(Locale.FRANCE, "%.1f km/h", it) } ?: "—"}", 9f, ink))
        item.addView(label("Rafales : ${data.gustKmh?.let { String.format(Locale.FRANCE, "%.1f km/h", it) } ?: "—"}", if (compact) 9f else 10f, ink))
        item.addView(label("Pluie : ${formatPrecipitationMm(data.precipitationMmForDisplay) ?: data.precipitationProbabilityForDisplay?.let { "$it %" } ?: "—"}", 9f, ink))
        data.description?.let {
            item.addView(label(it, 10f, muted).apply {
                if (compact) {
                    minLines = 2
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
            })
        }
        return item
    }

    private fun metNorwayDescription(code: String?): String? {
        val key = code?.substringBefore('_') ?: return null
        return when (key) {
            "clearsky" -> "Ciel dégagé"; "fair" -> "Beau temps"; "partlycloudy" -> "Partiellement nuageux"
            "cloudy" -> "Nuageux"; "fog" -> "Brouillard"
            "lightrain", "rain", "heavyrain", "rainshowers", "heavyrainshowers" -> "Pluie"
            "lightsnow", "snow", "heavysnow", "snowshowers" -> "Neige"
            "sleet", "lightsleet", "heavysleet" -> "Pluie et neige mêlées"
            "thunderstorm", "rainandthunder" -> "Orage"
            else -> code.replace('_', ' ')
        }
    }

    private fun displayModelName(name: String): String = when (name) {
        "Météo-France" -> "Météo-France"
        "ARPEGE" -> "ARPEGE Europe"
        "DWD / ICON EU" -> "ICON"
        "Infoclimat" -> "Infoclimat"
        "MET Norway" -> "MET Norway"
        "UKMO Global" -> "UKMO · Met Office"
        else -> name
    }


    private fun renderHomeSummary(
        start: Instant,
        sources: List<Pair<String, List<ForecastCardData>>>
    ): () -> Unit {
        fun addHorizonSummary(titleText: String, hours: Long) {
            val end = start.plusSeconds(hours * 3600L)
            val inWindow = sources.map { (name, forecasts) ->
                val selected = forecasts.filter { forecast ->
                    val instant = forecast.slotInstant
                    instant != null && !instant.isBefore(start) && instant.isBefore(end)
                }
                name to selected
            }
            val temperatures = inWindow.flatMap { (_, forecasts) ->
                forecasts.mapNotNull { forecast -> forecast.temperature?.takeIf { it.isFinite() } }
            }

            // Keep the summary identical to the amounts actually rendered in the hourly matrix,
            // including Infoclimat's three-hour blocks displayed at their window start.
            val rainTotalsBySource = sources.mapNotNull { (name, forecasts) ->
                PrecipitationAggregation.displayedWindowTotal(forecasts, start, hours)?.let { name to it }
            }
            val rainTotals = rainTotalsBySource.map { it.second }
            // The provider definitions are not interchangeable:
            // MET Norway supplies a 10-minute mean, Open-Meteo hourly values are instantaneous,
            // and Infoclimat has no compatible wind definition. Keep the two classes separate.
            val tenMinuteWindSources = inWindow.filter { it.first == "MET Norway" }
            val instantaneousWindSources = inWindow.filter {
                it.first == "Météo-France" || it.first == "ARPEGE" ||
                    it.first == "DWD / ICON EU" || it.first == "UKMO Global"
            }
            val tenMinuteWinds = tenMinuteWindSources.flatMap { (_, forecasts) ->
                forecasts.mapNotNull { forecast -> forecast.windKmh?.takeIf { it.isFinite() && it >= 0.0 } }
            }
            val instantaneousWinds = instantaneousWindSources.flatMap { (_, forecasts) ->
                forecasts.mapNotNull { forecast -> forecast.windKmh?.takeIf { it.isFinite() && it >= 0.0 } }
            }
            val gusts = inWindow.flatMap { (_, forecasts) ->
                forecasts.mapNotNull { forecast ->
                    forecast.gustKmh?.takeIf { it.isFinite() && it >= 0.0 }
                }
            }

            fun describeMaxSpread(
                sourceForecasts: List<Pair<String, List<ForecastCardData>>>,
                selector: (ForecastCardData) -> Double?,
                metric: String,
                suffix: String,
                decimals: Int,
                allowNegative: Boolean = false
            ): String? {
                val values = sourceForecasts.flatMap { (name, forecasts) ->
                    forecasts.mapNotNull { forecast ->
                        val instant = forecast.slotInstant
                            ?: return@mapNotNull null
                        val value = selector(forecast)?.takeIf { it.isFinite() && (allowNegative || it >= 0.0) }
                            ?: return@mapNotNull null
                        Triple(name, instant, value)
                    }
                }
                val largest = values.groupBy { it.second }.mapNotNull { (instant, entries) ->
                    if (entries.size < 2) return@mapNotNull null
                    val lowest = entries.minByOrNull { it.third } ?: return@mapNotNull null
                    val highest = entries.maxByOrNull { it.third } ?: return@mapNotNull null
                    Triple(highest.third - lowest.third, instant, lowest.first to highest.first)
                }.maxByOrNull { it.first } ?: return null
                val amount = largest.first
                val timezone = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
                    .getString("timezone", "Europe/Paris") ?: "Europe/Paris"
                return formatSpreadDescription(
                    metric = metric,
                    amount = amount,
                    unit = suffix,
                    decimals = decimals,
                    hour = formatHour(largest.second, timezone),
                    firstSource = displayModelName(largest.third.first),
                    secondSource = displayModelName(largest.third.second)
                )
            }
            val temperatureSpreadDetail = describeMaxSpread(inWindow, { it.temperature }, "température", " °C", 1, allowNegative = true)
            val windSpreadDetail = describeMaxSpread(
                instantaneousWindSources, { it.windKmh }, "vent instantané", " km/h", 0
            )

            fun formatRange(min: Double?, max: Double?, suffix: String, decimals: Int = 1): Pair<String, String> {
                if (min == null || max == null) return "—" to "—"
                val pattern = "%.${decimals}f"
                return String.format(Locale.FRANCE, pattern + suffix, min) to
                    String.format(Locale.FRANCE, pattern + suffix, max)
            }
            val temp = formatRange(temperatures.minOrNull(), temperatures.maxOrNull(), " °C")
            val rain = formatRange(rainTotals.minOrNull(), rainTotals.maxOrNull(), " mm")
            val tenMinuteWind = formatRange(tenMinuteWinds.minOrNull(), tenMinuteWinds.maxOrNull(), " km/h", 0)
            val instantaneousWind = formatRange(instantaneousWinds.minOrNull(), instantaneousWinds.maxOrNull(), " km/h", 0)
            val gustMax = gusts.maxOrNull()?.let { String.format(Locale.FRANCE, "%.0f km/h", it) } ?: "—"
            val rainSpreadComparison = PrecipitationAggregation.compareMaxIntervalSpread(sources, start, end)
            val rainySources = rainTotalsBySource.count { it.second >= 0.1 }
            val rainSourceCount = rainTotalsBySource.size

            val panel = card().apply { setPadding(dp(10), dp(10), dp(10), dp(10)) }
            val prefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
            val preferenceKey = "upcoming_summary_expanded_${hours}h"
            var expanded = prefs.getBoolean(preferenceKey, true)
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
            }
            header.addView(title(titleText, 15f).apply { setTextColor(blue) },
                LinearLayout.LayoutParams(0, -2, 1f))
            val expandIndicator = label(if (expanded) "▾" else "▸", 20f, blue, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(8), 0, dp(2), 0)
            }
            header.addView(expandIndicator, LinearLayout.LayoutParams(dp(30), dp(34)))
            val details = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                visibility = if (expanded) View.VISIBLE else View.GONE
            }
            val table = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            fun addRow(values: List<String>, header: Boolean = false, shaded: Boolean = false) {
                val line = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    if (header) setBackgroundColor(tableHeaderColor) else if (shaded) setBackgroundColor(tableStripeColor)
                    setPadding(dp(4), dp(8), dp(4), dp(8))
                }
                val weights = listOf(1.3f, 1.05f, 1.05f)
                values.forEachIndexed { index, text ->
                    val cell = label(text, if (header) 10f else 11f, if (header) muted else ink, header || index == 0)
                    cell.gravity = if (index == 0) Gravity.CENTER_VERTICAL else Gravity.CENTER
                    cell.maxLines = 2
                    line.addView(cell, LinearLayout.LayoutParams(0, -2, weights[index]))
                }
                table.addView(line, LinearLayout.LayoutParams(-1, -2))
            }
            addRow(listOf("Prévisions", "Min\nPériode", "Max\nPériode"), header = true)
            addRow(listOf("Température", temp.first, temp.second), shaded = true)
            addRow(listOf("Pluie", rain.first, rain.second))
            addRow(listOf("Vent moyen\nMET Norway", tenMinuteWind.first, tenMinuteWind.second), shaded = true)
            addRow(listOf("Vent instantané\nOpen-Meteo", instantaneousWind.first, instantaneousWind.second))
            addRow(listOf("Rafales max", "—", gustMax), shaded = true)
            details.addView(table, LinearLayout.LayoutParams(-1, -2))
            val rainCountText = if (rainSourceCount > 0) {
                "Sources annonçant de la pluie : $rainySources/$rainSourceCount"
            } else {
                "Sources annonçant de la pluie : indisponible"
            }
            details.addView(label(rainCountText, 10f, ink, true).apply { setPadding(0, dp(6), 0, 0) })
            val rainSpreadDetail = rainSpreadComparison?.let { comparison ->
                val timezone = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
                    .getString("timezone", "Europe/Paris") ?: "Europe/Paris"
                formatSpreadDescription(
                    metric = "pluie",
                    amount = comparison.spread,
                    unit = " mm",
                    decimals = 1,
                    hour = formatHour(comparison.intervalStart, timezone),
                    firstSource = displayModelName(comparison.minimumSource),
                    secondSource = displayModelName(comparison.maximumSource)
                )
            } ?: "Écart pluie max : non calculable (moins de deux modèles avec un même intervalle de pluie valide)."
            val spreadDetails = listOfNotNull(temperatureSpreadDetail, rainSpreadDetail, windSpreadDetail)
            val explanation = spreadDetails.joinToString("\n")
            details.addView(label(explanation, 9f, muted).apply { setPadding(0, dp(5), 0, 0) })
            panel.addView(header, LinearLayout.LayoutParams(-1, -2))
            panel.addView(details, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            header.setOnClickListener {
                expanded = !expanded
                details.visibility = if (expanded) View.VISIBLE else View.GONE
                expandIndicator.text = if (expanded) "▾" else "▸"
                header.contentDescription = "$titleText, ${if (expanded) "section ouverte" else "section repliée"}"
                prefs.edit().putBoolean(preferenceKey, expanded).apply()
            }
            header.contentDescription = "$titleText, ${if (expanded) "section ouverte" else "section repliée"}"
            comparisonContainer.addView(panel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }

        addHorizonSummary("Prochaines 6 heures", 6L)
        addHorizonSummary("Prochaines 12 heures", 12L)
        addHorizonSummary("Prochaines 24h", 24L)
        return { addHorizonSummary("Tendance des prochaines 48 h", 48L) }
    }


    private fun renderComparison(start: Instant, sources: List<Pair<String, List<ForecastCardData>>>) {
        comparisonContainer.removeAllViews()
        val availabilityEnd = start.plusSeconds(24 * 3600L)
        val availableSources = sources.count { (_, forecasts) ->
            forecasts.any { forecast ->
                val instant = forecast.slotInstant
                instant != null && !instant.isBefore(start) && instant.isBefore(availabilityEnd) &&
                    (forecast.temperature != null || forecast.windKmh != null ||
                        forecast.precipitationMmValidated != null ||
                        forecast.precipitationProbabilityForDisplay != null ||
                        forecast.humidityPercent != null)
            }
        }
        comparisonContainer.addView(label(
            "Sources avec au moins une donnée exploitable sur les prochaines 24 h : ${availableSources}/${sources.size}",
            12f, if (availableSources == sources.size) Color.rgb(35, 130, 85) else muted, true
        ).apply { setPadding(0, 0, 0, dp(8)) })
        latestForecastRefreshAt?.let { refreshedAt ->
            val formatted = Instant.ofEpochMilli(refreshedAt).atZone(ZoneId.of("Europe/Paris"))
                .format(DateTimeFormatter.ofPattern("dd/MM 'à' HH:mm", Locale.FRANCE))
            comparisonContainer.addView(label(
                "Dernière actualisation des prévisions le $formatted", 9f, muted
            ).apply { setPadding(0, 0, 0, dp(8)) })
        }
        if (latestForecastStaleSources.isNotEmpty()) {
            comparisonContainer.addView(label(
                "Cache utilisé après échec d'actualisation : ${latestForecastStaleSources.joinToString(", ")}.",
                10f, muted
            ).apply { setPadding(0, 0, 0, dp(8)) })
        }
        if (availableSources == 0) {
            comparisonContainer.addView(card().apply {
                addView(label("Aucune prévision exploitable pour le moment. Utilisez « Actualiser » pour réessayer.", 13f, muted))
            })
            return
        }
        val add48HourTrend = renderHomeSummary(start, sources)
        val matrixCard = card().apply { setPadding(dp(8), dp(10), dp(8), dp(10)) }
        val matrixPrefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        val matrixPreferenceKey = "upcoming_matrix_expanded"
        var matrixExpanded = matrixPrefs.getBoolean(matrixPreferenceKey, true)
        val matrixHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
        }
        matrixHeader.addView(title("Prochaines 24 h par heure", 15f).apply { setTextColor(blue) },
            LinearLayout.LayoutParams(0, -2, 1f))
        val matrixExpandIndicator = label(if (matrixExpanded) "▾" else "▸", 20f, blue, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), 0, dp(2), 0)
        }
        matrixHeader.addView(matrixExpandIndicator, LinearLayout.LayoutParams(dp(30), dp(34)))
        val matrixDetails = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (matrixExpanded) View.VISIBLE else View.GONE
        }
        matrixDetails.addView(label("Prévisions détaillées, heure par heure.", 11f, muted).apply {
            setPadding(0, 0, 0, dp(8))
        })
        val zone = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
            .getString("timezone", "Europe/Paris") ?: "Europe/Paris"
        val matrixRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        matrixRow.addView(TemperatureMatrixLabelsView(sources),
            LinearLayout.LayoutParams(dp(100), -2))
        val matrixScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = true
            clipToPadding = false
        }
        matrixScroll.addView(TemperatureMatrixView(sources, start, zone))
        matrixRow.addView(matrixScroll, LinearLayout.LayoutParams(0, -2, 1f))
        matrixDetails.addView(matrixRow, LinearLayout.LayoutParams(-1, -2))
        matrixDetails.addView(justifiedLabel(
            "Couleur de fond : température.\nGoutte bleue : pluie prévue ; quantité en mm lorsqu'elle est disponible.\nPour Infoclimat, les gouttes couvrent les 3 heures concernées par le cumul ; elles ne représentent pas trois cumuls horaires distincts.",
            10f, muted
        ).apply { setPadding(dp(2), dp(8), dp(2), 0) })
        matrixCard.addView(matrixHeader, LinearLayout.LayoutParams(-1, -2))
        matrixCard.addView(matrixDetails, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        matrixHeader.setOnClickListener {
            matrixExpanded = !matrixExpanded
            matrixDetails.visibility = if (matrixExpanded) View.VISIBLE else View.GONE
            matrixExpandIndicator.text = if (matrixExpanded) "▾" else "▸"
            matrixHeader.contentDescription = "Prochaines 24 h par heure, ${if (matrixExpanded) "section ouverte" else "section repliée"}"
            matrixPrefs.edit().putBoolean(matrixPreferenceKey, matrixExpanded).apply()
        }
        matrixHeader.contentDescription = "Prochaines 24 h par heure, ${if (matrixExpanded) "section ouverte" else "section repliée"}"
        add48HourTrend()
        comparisonContainer.addView(matrixCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
    }

    private inner class TemperatureMatrixLabelsView(
        private val sources: List<Pair<String, List<ForecastCardData>>>
    ) : View(this@MainActivity) {
        private val modelColors = listOf(
            Color.rgb(38, 112, 220), Color.rgb(225, 126, 40), Color.rgb(35, 150, 100),
            Color.rgb(145, 90, 190), Color.rgb(40, 150, 190), Color.rgb(190, 105, 150)
        )
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val headerHeight = dp(30).toFloat()
        private val rowHeight = dp(42).toFloat()

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val desiredHeight = (headerHeight + rowHeight * sources.size + dp(4)).toInt()
            setMeasuredDimension(dp(100), resolveSize(desiredHeight, heightMeasureSpec))
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            paint.style = Paint.Style.FILL
            paint.color = surface
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.color = muted
            paint.textSize = dp(9).toFloat()
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText("Modèle", dp(2).toFloat(), headerHeight - dp(9), paint)
            sources.forEachIndexed { index, source ->
                val top = headerHeight + rowHeight * index
                paint.color = modelColors[index % modelColors.size]
                paint.textSize = dp(10).toFloat()
                canvas.drawText(displayModelName(source.first), dp(2).toFloat(),
                    top + rowHeight * 0.58f, paint)
            }
        }
    }

    private inner class TemperatureMatrixView(
        private val sources: List<Pair<String, List<ForecastCardData>>>,
        private val start: Instant,
        private val timezone: String
    ) : View(this@MainActivity) {
        private val modelColors = listOf(
            Color.rgb(38, 112, 220), Color.rgb(225, 126, 40), Color.rgb(35, 150, 100),
            Color.rgb(145, 90, 190), Color.rgb(40, 150, 190), Color.rgb(190, 105, 150)
        )
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val cellWidth = dp(46).toFloat()
        private val headerHeight = dp(30).toFloat()
        private val rowHeight = dp(42).toFloat()
        private val hours = (0 until 24).map { start.plusSeconds(it * 3600L) }
        private val temperatureValues = sources.map { (_, forecasts) ->
            forecasts.mapNotNull { forecast ->
                val instant = forecast.slotInstant ?: return@mapNotNull null
                val hour = ((instant.epochSecond - start.epochSecond) / 3600L).toInt()
                val value = forecast.temperature?.takeIf { it.isFinite() }
                if (hour in 0..23 && value != null) hour to value else null
            }.toMap()
        }
        private val rainValues = sources.map { (name, forecasts) ->
            forecasts.mapNotNull { forecast ->
                val isInfoclimat = name == "Infoclimat"
                val displayInstant = forecast.precipitationDisplayInstant()
                    ?: return@mapNotNull null
                val expectedDuration = if (name == "Infoclimat") 10800L else 3600L
                if (forecast.precipitationIntervalSeconds != expectedDuration) return@mapNotNull null
                if (forecast.precipitationMmForDisplay == null && forecast.precipitationProbabilityForDisplay == null) {
                    return@mapNotNull null
                }
                val firstHour = ((displayInstant.epochSecond - start.epochSecond) / 3600L).toInt()
                val coveredHours = if (isInfoclimat) 3 else 1
                (firstHour until firstHour + coveredHours)
                    .filter { it in 0..23 }
                    .map { it to forecast.rainExpected }
            }.flatten().toMap()
        }
        // Les modèles horaires sont affichés à l'heure de fin de leur cumul,
        // identique à l'heure de la carte de détail. Infoclimat reste au début de sa fenêtre 3 h.
        private val rainAmounts = sources.map { (name, forecasts) ->
            forecasts.mapNotNull { forecast ->
                val displayInstant = forecast.precipitationDisplayInstant()
                    ?: return@mapNotNull null
                val hour = ((displayInstant.epochSecond - start.epochSecond) / 3600L).toInt()
                val amount = forecast.precipitationMmForDisplay ?: return@mapNotNull null
                if (hour in 0..23) hour to amount else null
            }.toMap()
        }
        private val allTemperatures = temperatureValues.flatMap { it.values }
        private val minTemperature = allTemperatures.minOrNull() ?: 0.0
        private val maxTemperature = allTemperatures.maxOrNull() ?: 1.0

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val desiredWidth = (cellWidth * 24).toInt()
            val desiredHeight = (headerHeight + rowHeight * sources.size + dp(4)).toInt()
            setMeasuredDimension(
                resolveSize(desiredWidth, widthMeasureSpec).coerceAtLeast(desiredWidth),
                resolveSize(desiredHeight, heightMeasureSpec)
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            paint.style = Paint.Style.FILL
            paint.textSize = dp(9).toFloat()
            paint.color = muted
            paint.textAlign = Paint.Align.CENTER
            hours.forEachIndexed { index, instant ->
                val x = cellWidth * (index + 0.5f)
                canvas.drawText(formatHour(instant, timezone), x, headerHeight - dp(9), paint)
            }
            sources.forEachIndexed { modelIndex, source ->
                val top = headerHeight + rowHeight * modelIndex
                hours.forEachIndexed { hourIndex, _ ->
                    val left = cellWidth * hourIndex + dp(2)
                    val right = cellWidth * (hourIndex + 1) - dp(2)
                    val cellTop = top + dp(3)
                    val cellBottom = top + rowHeight - dp(3)
                    val temperature = temperatureValues[modelIndex][hourIndex]
                    if (temperature != null) {
                        val range = (maxTemperature - minTemperature).coerceAtLeast(1.0)
                        val normalized = ((temperature - minTemperature) / range).coerceIn(0.0, 1.0)
                        val color = temperatureColor(normalized.toFloat())
                        paint.color = color
                        canvas.drawRoundRect(left, cellTop, right, cellBottom, dp(5).toFloat(), dp(5).toFloat(), paint)
                        paint.color = Color.rgb(35, 35, 35)
                        paint.textAlign = Paint.Align.CENTER
                        paint.textSize = dp(10).toFloat()
                        canvas.drawText(String.format(Locale.FRANCE, "%.0f°", temperature), (left + right) / 2f, cellTop + dp(15), paint)
                    } else {
                        paint.color = tableStripeColor
                        canvas.drawRoundRect(left, cellTop, right, cellBottom, dp(5).toFloat(), dp(5).toFloat(), paint)
                        paint.color = muted
                        paint.textAlign = Paint.Align.CENTER
                        paint.textSize = dp(9).toFloat()
                        canvas.drawText("—", (left + right) / 2f, cellTop + dp(17), paint)
                    }
                    val amount = rainAmounts[modelIndex][hourIndex]
                    val amountText = amount?.takeIf { it > 0.0 }?.let { formatPrecipitationMm(it) }
                    val rainExpected = rainValues[modelIndex][hourIndex] == true
                    // Le cumul en mm est une donnée distincte du signal de pluie :
                    // ne pas le masquer lorsque rainExpected est faux.
                    val centerX = (left + right) / 2f
                    // Une case sans température est affichée avec un tiret :
                    // elle ne doit jamais recevoir de goutte ni de quantité.
                    if (shouldShowRainDrop(temperature != null, rainExpected, amountText)) {
                        paint.color = Color.rgb(15, 105, 220)
                        val radius = dp(4).toFloat()
                        paint.textSize = dp(7).toFloat()
                        // Lecture verticale : température, goutte, puis quantité.
                        val centerY = if (amountText != null) cellBottom - dp(13) else cellBottom - dp(8)
                        val drop = Path().apply {
                            moveTo(centerX, centerY - radius)
                            cubicTo(centerX + radius * 0.55f, centerY - radius * 0.25f,
                                centerX + radius, centerY + radius * 0.3f, centerX, centerY + radius)
                            cubicTo(centerX - radius, centerY + radius * 0.3f,
                                centerX - radius * 0.55f, centerY - radius * 0.25f, centerX, centerY - radius)
                            close()
                        }
                        canvas.drawPath(drop, paint)
                    }
                    if (temperature != null) amountText?.let { text ->
                        paint.color = ink
                        paint.textAlign = Paint.Align.CENTER
                        paint.textSize = dp(7).toFloat()
                        canvas.drawText(text, centerX, cellBottom - dp(1), paint)
                    }
                }
            }
        }

        private fun temperatureColor(value: Float): Int {
            val cold = floatArrayOf(125f, 185f, 238f)
            val mild = floatArrayOf(246f, 232f, 164f)
            val hot = floatArrayOf(232f, 135f, 105f)
            val from = if (value < 0.5f) cold else mild
            val to = if (value < 0.5f) mild else hot
            val amount = if (value < 0.5f) value * 2f else (value - 0.5f) * 2f
            fun channel(index: Int) = (from[index] + (to[index] - from[index]) * amount).toInt().coerceIn(0, 255)
            return Color.rgb(channel(0), channel(1), channel(2))
        }
    }

    private fun locateMe() {
        val hasCoarsePermission =
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasFinePermission =
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val locationPrefs = getSharedPreferences("meteo_preferences", MODE_PRIVATE)
        val precisionPrompted = locationPrefs.getBoolean("precise_location_permission_prompted", false)
        if (!hasFinePermission && !precisionPrompted) {
            // Ask for precise access once, including after an upgrade from the old coarse-only version.
            // Record the choice only after Android returns a granted location permission.
            requestPermissions(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ),
                4102
            )
            return
        }
        if (!hasCoarsePermission && !hasFinePermission) {
            weatherStatus.text = "Autorisation refusée. Choisissez une ville manuellement ou activez la localisation dans les paramètres Android."
            return
        }

        val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        // Prefer GPS when precise permission is granted; network remains the fallback.
        val requestedProviders = if (hasFinePermission) {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        } else {
            listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        }
        val providers = requestedProviders.filter { provider ->
            try { manager.isProviderEnabled(provider) } catch (_: Exception) { false }
        }
        if (providers.isEmpty()) {
            weatherStatus.text = "Activez la localisation Android pour utiliser Ma position."
            return
        }

        weatherStatus.text = "Localisation ponctuelle en cours…"
        var completed = false
        var activeListener: LocationListener? = null

        fun finishWith(location: Location?) {
            if (completed) return
            completed = true
            activeListener?.let { runCatching { manager.removeUpdates(it) } }
            if (location != null) {
                saveCurrentLocation(location)
            } else {
                val fallback = providers.asSequence()
                    .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
                    .filter {
                        System.currentTimeMillis() - it.time in 0..10 * 60 * 1000L && it.hasAccuracy()
                    }
                    .minByOrNull { it.accuracy }
                if (fallback != null) saveCurrentLocation(fallback)
                else weatherStatus.text = "Position indisponible. Vérifiez la localisation Android et réessayez."
            }
        }

        // Reuse only a very recent cached fix, preferring the best reported accuracy.
        val recentLocation = providers.asSequence()
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time in 0..2 * 60 * 1000L && it.hasAccuracy() }
            .minByOrNull { it.accuracy }
        if (recentLocation != null) {
            finishWith(recentLocation)
            return
        }

        // Try GPS first when precise permission is available, then network/passive providers.
        // Fall back to a recent cached position instead of leaving the button stuck.
        mainHandler.postDelayed({ finishWith(null) }, 20_000L)
        if (Build.VERSION.SDK_INT >= 30) {
            val requestedProviderIndexes = mutableSetOf<Int>()
            var activeProviderRequests = 0
            var requestProvider: ((Int) -> Unit)? = null

            fun requestNextUntriedProvider() {
                val nextIndex = providers.indices.firstOrNull { it !in requestedProviderIndexes }
                if (nextIndex != null) requestProvider?.invoke(nextIndex)
                else if (activeProviderRequests == 0) finishWith(null)
            }

            requestProvider = { index ->
                if (!completed && index in providers.indices && requestedProviderIndexes.add(index)) {
                    activeProviderRequests++
                    try {
                        manager.getCurrentLocation(providers[index], null, mainExecutor) { location ->
                            if (!completed) {
                                activeProviderRequests--
                                if (location != null) finishWith(location)
                                else requestNextUntriedProvider()
                            }
                        }
                    } catch (_: SecurityException) {
                        activeProviderRequests--
                        requestNextUntriedProvider()
                    } catch (_: IllegalArgumentException) {
                        activeProviderRequests--
                        requestNextUntriedProvider()
                    }
                }
            }

            requestProvider?.invoke(0)
            // Let another provider start after 8 s, but do not finish while an earlier
            // provider still has an outstanding location request.
            if (providers.size > 1) {
                mainHandler.postDelayed({ requestProvider?.invoke(1) }, 8_000L)
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) = finishWith(location)
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
                @Suppress("DEPRECATION")
                override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
            }
            activeListener = listener
            try {
                providers.forEach { provider ->
                    manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                }
            } catch (_: SecurityException) {
                finishWith(null)
            } catch (_: IllegalArgumentException) {
                finishWith(null)
            }
        }
    }

    private fun resolveLocationTimezone(latitude: Double, longitude: Double): String {
        // Même en France, le fuseau peut différer de celui du téléphone (DOM-TOM,
        // déplacement à l'étranger avec une SIM française, etc.). Les coordonnées
        // déterminent le fuseau ; le fuseau système n'est qu'un repli réseau.
        val connection = runCatching {
            val coordinateQuery = "latitude=" + String.format(Locale.US, "%.6f", latitude) +
                "&longitude=" + String.format(Locale.US, "%.6f", longitude)
            (java.net.URL(
                "https://api.open-meteo.com/v1/forecast?" + coordinateQuery + "&current=temperature_2m&timezone=auto"
            ).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/json")
            }
        }.getOrNull() ?: return java.time.ZoneId.systemDefault().id
        return try {
            if (connection.responseCode !in 200..299) return java.time.ZoneId.systemDefault().id
            val body = BoundedIo.readText(connection.inputStream, 256L * 1024L)
            val zone = org.json.JSONObject(body).optString("timezone").takeIf { it.isNotBlank() }
            zone?.let { runCatching { java.time.ZoneId.of(it).id }.getOrNull() }
                ?: java.time.ZoneId.systemDefault().id
        } catch (_: Exception) {
            java.time.ZoneId.systemDefault().id
        } finally {
            connection.disconnect()
        }
    }

    private fun saveCurrentLocation(location:Location) {
        weatherStatus.text = "Recherche du nom de la commune…"
        worker.execute {
            val locationInfo = try {
                @Suppress("DEPRECATION")
                val addresses = Geocoder(this, Locale.FRANCE).getFromLocation(location.latitude, location.longitude, 1)
                val address = addresses?.firstOrNull()
                val countryCode = address?.countryCode?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
                val countryName = address?.countryName?.trim()?.takeIf { it.isNotBlank() }
                    ?: countryCode ?: "Pays inconnu"
                val cityName = listOfNotNull(
                    (address?.locality ?: address?.subLocality ?: address?.subAdminArea)?.takeIf { it.isNotBlank() },
                    address?.subAdminArea?.takeIf { it.isNotBlank() && it != address?.locality },
                    address?.adminArea?.takeIf { it.isNotBlank() },
                    countryName.takeIf { it != "Pays inconnu" }
                ).distinct().joinToString(", ").ifBlank { "Position actuelle" }
                Triple(cityName, countryName, countryCode)
            } catch (_: Exception) {
                Triple("Position actuelle", "Pays inconnu", null)
            }
            val timezone = resolveLocationTimezone(location.latitude, location.longitude)
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                clearWeatherCachesForLocationChange(location.latitude, location.longitude)
                getSharedPreferences("meteo_preferences", MODE_PRIVATE).edit()
                    .putString("city", locationInfo.first)
                    .putString("latitude", location.latitude.toString())
                    .putString("longitude", location.longitude.toString())
                    .putString("timezone", timezone)
                    .putString("country", locationInfo.second)
                    .putString("country_code", locationInfo.third)
                    .remove("vigilance_department_code")
                    .remove("vigilance_department_name")
                    .remove("vigilance_department_page_slug")
                    .apply()
                selectedCity.text = locationInfo.first
                cityInput.setText(locationInfo.first.substringBefore(","))
                searchVisible = false
                searchPanel.visibility = View.GONE
                renderOfficialVigilanceCard()
                if (outingsContainer.visibility == View.VISIBLE) renderOutingAdviceContent()
                refreshWeather(forceRefresh = true)
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if (requestCode == 4102) {
            val hasLocationPermission =
                checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (hasLocationPermission) {
                getSharedPreferences("meteo_preferences", MODE_PRIVATE).edit()
                    .putBoolean("precise_location_permission_prompted", true)
                    .apply()
                locateMe()
            } else {
                weatherStatus.text = "Autorisation refusée. Choisissez une ville manuellement ou activez la localisation dans les paramètres Android."
            }
        }
    }

    // Une quantité source est validée une seule fois dans ForecastCardData, puis
    // réutilisée par tous les écrans. Seule sa représentation textuelle est formatée.
    private fun formatPrecipitationMm(value: Double?): String? =
        value?.let { String.format(Locale.FRANCE, "%.1f mm", it) }

    private fun formatHour(instant: Instant, timezone: String): String =
        DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE).withZone(SafeTimeZone.from(timezone)).format(instant)

    private fun formatDateTime(instant: Instant, timezone: String): String =
        DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.FRANCE).withZone(SafeTimeZone.from(timezone)).format(instant)

    override fun onDestroy() {
        if (updateReceiverRegistered) {
            try { unregisterReceiver(updateReceiver) } catch (_: IllegalArgumentException) {}
            updateReceiverRegistered = false
        }
        worker.shutdownNow()
        super.onDestroy()
    }

    // TextView's integer properties are available from minSdk 26. The values below are
    // the platform constants JUSTIFICATION_MODE_INTER_WORD (1) and BREAK_STRATEGY_SIMPLE (0).
    // Using their stable values avoids a false API-29 warning on these inlined constants.
    @SuppressLint("WrongConstant") // Documented platform value: JUSTIFICATION_MODE_INTER_WORD (1).
    private fun TextView.applyInterWordJustification() {
        justificationMode = 1
    }

    @SuppressLint("WrongConstant") // Documented platform value: BREAK_STRATEGY_SIMPLE (0).
    private fun TextView.applySimpleBreakStrategy() {
        breakStrategy = 0
        hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
    }

    private fun justifiedLabel(value: String, size: Float, color: Int, bold: Boolean = false) =
        label(value, size, color, bold).apply {
            gravity = Gravity.START
            textAlignment = View.TEXT_ALIGNMENT_GRAVITY
            applyInterWordJustification()
        }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value; textSize = 18f; setTextColor(ink); setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(22), 0, dp(10))
    }
    private fun title(value: String, size: Float) = TextView(this).apply {
        text = value; textSize = size; setTextColor(ink); setTypeface(null, Typeface.BOLD); setPadding(0, dp(3), 0, dp(4))
    }
    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); if (bold) setTypeface(null, Typeface.BOLD); setPadding(0, dp(2), 0, dp(2))
    }
    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(14))
        background = rounded(surface, 16); elevation = dp(1).toFloat()
    }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class ProviderSection(
        val name: String,
        val subtitle: String,
        val forecasts: List<ForecastCardData>,
        val status: String
    )

}
