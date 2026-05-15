package com.example.antharjalawatch

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.TileOverlay
import com.google.android.gms.maps.model.TileOverlayOptions
import com.google.maps.android.heatmaps.Gradient
import com.google.maps.android.heatmaps.HeatmapTileProvider
import com.google.maps.android.heatmaps.WeightedLatLng
import kotlin.math.roundToInt

data class BorewellRecord(
    val area: String,
    val depthFeet: Float,
    val diggingYear: Int,
    val yieldInches: Float,
    val latitude: Double,
    val longitude: Double
) {
    val position: LatLng get() = LatLng(latitude, longitude)
    val clusterKey: String get() = "${(latitude * 50).roundToInt()}:${(longitude * 50).roundToInt()}"
}

data class ClusterSummary(
    val key: String,
    val records: List<BorewellRecord>
) {
    val averageDepth: Float = records.map { it.depthFeet }.average().toFloat()
    val averageYield: Float = records.map { it.yieldInches }.average().toFloat()
    val center: LatLng = LatLng(
        records.map { it.latitude }.average(),
        records.map { it.longitude }.average()
    )
    val stress: Double = when {
        averageDepth >= 125f || averageYield <= 1.8f -> 1.0
        averageDepth >= 95f || averageYield <= 2.6f -> 0.65
        else -> 0.25
    }
}

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var content: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var alertText: TextView
    private var activeMapPanel: GpsClusterHeatmapPanel? = null

    private val colors = AppColors()
    private val records = mutableListOf(
        BorewellRecord("North cluster", 72f, 2016, 4.1f, 12.9754, 77.5946),
        BorewellRecord("Market road", 98f, 2013, 2.8f, 12.9822, 77.6033),
        BorewellRecord("Temple side", 136f, 2011, 1.7f, 12.9712, 77.6128),
        BorewellRecord("School lane", 116f, 2018, 2.2f, 12.9638, 77.5924)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("anthar_jala_watch", Context.MODE_PRIVATE)
        loadSavedRecord()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(colors.background)
        }
        setContentView(root)

        root.addView(buildHeader())
        root.addView(buildTabs())

        val scrollView = ScrollView(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(24))
        }
        scrollView.addView(content)
        root.addView(scrollView, LinearLayout.LayoutParams(match(), 0, 1f))

        showDashboard()
    }

    override fun onResume() {
        super.onResume()
        activeMapPanel?.onResume()
    }

    override fun onPause() {
        activeMapPanel?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        activeMapPanel?.onDestroy()
        super.onDestroy()
    }

    private fun buildHeader(): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(14))
            setBackgroundColor(Color.WHITE)
            addView(label("Anthar-Jala Watch", 25f, colors.ink, true))
            addView(label("Google Maps Heatmap + GPS Cluster Average", 14f, colors.muted, false).withTop(dp(4)))
        }
    }

    private fun buildTabs(): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.WHITE)
            addView(tab("Log", ::showDashboard), LinearLayout.LayoutParams(0, dp(44), 1f))
            addView(tab("Map", ::showMapOnly), LinearLayout.LayoutParams(0, dp(44), 1f).withMargins(dp(8), 0, 0, 0))
            addView(tab("Recharge", ::showRechargeGuide), LinearLayout.LayoutParams(0, dp(44), 1f).withMargins(dp(8), 0, 0, 0))
            addView(tab("Privacy", ::showPrivacyPolicy), LinearLayout.LayoutParams(0, dp(44), 1f).withMargins(dp(8), 0, 0, 0))
        }
    }

    private fun tab(text: String, action: () -> Unit): Button {
        return Button(this).apply {
            this.text = text
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(colors.teal)
            setOnClickListener { action() }
        }
    }

    private fun clearContent() {
        activeMapPanel?.onDestroy()
        activeMapPanel = null
        content.removeAllViews()
    }

    private fun showDashboard() {
        clearContent()
        content.addView(sectionTitle("Borewell Log"))
        content.addView(info("Enter area-level borewell data with approximate GPS coordinates. The app groups nearby points into one GPS cluster."))

        val areaInput = input("Area / landmark only", prefs.getString("area", "My area") ?: "My area", false)
        val depthInput = input("Depth of water in feet", prefs.getFloat("depth", 105f).toString(), true)
        val yearInput = input("Year of digging", prefs.getInt("year", 2018).toString(), true)
        val yieldInput = input("Current yield in inches", prefs.getFloat("yield", 2.4f).toString(), true)
        val latInput = input("Latitude", prefs.getString("lat", "12.9716") ?: "12.9716", true)
        val lngInput = input("Longitude", prefs.getString("lng", "77.5946") ?: "77.5946", true)

        listOf(areaInput, depthInput, yearInput, yieldInput, latInput, lngInput).forEachIndexed { index, view ->
            content.addView(view.withTop(if (index == 0) dp(10) else dp(8)))
        }

        val saveButton = Button(this).apply {
            text = "Update GPS Cluster Heatmap"
            textSize = 15f
            setTextColor(Color.WHITE)
            setBackgroundColor(colors.green)
            setOnClickListener {
                saveRecord(areaInput, depthInput, yearInput, yieldInput, latInput, lngInput)
            }
        }
        content.addView(saveButton.withTop(dp(12)))

        statusText = label("", 15f, colors.ink, true)
        alertText = label("", 14f, colors.danger, true)
        content.addView(statusText.withTop(dp(16)))
        content.addView(alertText.withTop(dp(8)))

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val selected = selectedCluster()
        activeMapPanel = GpsClusterHeatmapPanel(this, records, selected.key, colors)
        row.addView(activeMapPanel, LinearLayout.LayoutParams(0, dp(285), 1f))
        row.addView(DepthScaleView(this, selected.averageDepth), LinearLayout.LayoutParams(dp(76), dp(285)).withMargins(dp(12), 0, 0, 0))
        content.addView(row.withTop(dp(14)))

        content.addView(legend().withTop(dp(8)))
        content.addView(sectionTitle("Impact Goals").withTop(dp(18)))
        content.addView(bullet("Water sustainability through community planning."))
        content.addView(bullet("Early warning before summer borewell failures."))
        content.addView(bullet("Make invisible groundwater stress visible."))
        refreshSummary()
    }

    private fun showMapOnly() {
        clearContent()
        val selected = selectedCluster()
        content.addView(sectionTitle("Google Maps Heatmap"))
        content.addView(info("This screen uses Google Maps API with the Maps Utility HeatmapTileProvider. Heat intensity is weighted by groundwater stress."))
        val mapPanel = GpsClusterHeatmapPanel(this, records, selected.key, colors)
        activeMapPanel = mapPanel
        content.addView(mapPanel.withTop(dp(12)), LinearLayout.LayoutParams(match(), dp(390)))
        content.addView(legend().withTop(dp(10)))
        content.addView(sectionTitle("GPS Cluster Result").withTop(dp(18)))
        content.addView(label(clusterSummaryText(selected), 15f, colors.ink, true))
        content.addView(label(buildAlert(selected), 15f, colors.danger, true).withTop(dp(8)))
    }

    private fun showRechargeGuide() {
        clearContent()
        content.addView(sectionTitle("Recharge Guide"))
        content.addView(info("Simple field actions that help rainwater enter the ground instead of running away."))
        content.addView(guideStep("1", "Rooftop rain pipe", "Route roof water through a mesh filter into a recharge pit."))
        content.addView(guideStep("2", "Recharge pit", "Dig a 3 ft x 3 ft pit, fill with gravel, sand, and broken brick layers."))
        content.addView(guideStep("3", "Contour trench", "Create shallow trenches along the slope to slow storm-water flow."))
        content.addView(guideStep("4", "Community desilting", "Clean ponds and open wells before monsoon so storage volume increases."))
        content.addView(sectionTitle("Privacy Rule").withTop(dp(18)))
        content.addView(info("The app stores area names and approximate GPS cluster coordinates for heatmap analysis. Avoid exact house-level coordinates."))
    }

    private fun showPrivacyPolicy() {
        clearContent()
        content.addView(sectionTitle("Privacy Policy"))
        content.addView(info("Anthar-Jala Watch is designed as a community tool while protecting individual privacy."))
        content.addView(sectionTitle("Data Collection").withTop(dp(18)))
        content.addView(bullet("Collects area/landmark, approximate latitude/longitude, depth, digging year, and yield."))
        content.addView(bullet("Uses GPS cluster averaging instead of showing exact house-level borewell results."))
        content.addView(bullet("Stores the latest demo entry locally on the device."))
        content.addView(sectionTitle("How Data Is Used").withTop(dp(18)))
        content.addView(bullet("Nearby coordinates are grouped into a GPS cluster."))
        content.addView(bullet("Average depth and average yield decide the cluster result."))
        content.addView(bullet("Weighted GPS points are passed to Google Maps heatmap overlay."))
    }

    private fun saveRecord(
        areaInput: EditText,
        depthInput: EditText,
        yearInput: EditText,
        yieldInput: EditText,
        latInput: EditText,
        lngInput: EditText
    ) {
        val area = areaInput.text.toString().trim().ifEmpty { "My area" }
        val depth = depthInput.text.toString().toFloatOrNull()
        val year = yearInput.text.toString().toIntOrNull()
        val yield = yieldInput.text.toString().toFloatOrNull()
        val lat = latInput.text.toString().toDoubleOrNull()
        val lng = lngInput.text.toString().toDoubleOrNull()

        if (depth == null || year == null || yield == null || lat == null || lng == null ||
            depth <= 0f || yield < 0f || year < 1950 || lat !in -90.0..90.0 || lng !in -180.0..180.0
        ) {
            Toast.makeText(this, "Please enter valid borewell and GPS details.", Toast.LENGTH_SHORT).show()
            return
        }

        val record = BorewellRecord(area, depth, year, yield, lat, lng)
        val index = records.indexOfFirst { it.area.equals(area, ignoreCase = true) }
        if (index >= 0) records[index] = record else records.add(record)

        prefs.edit()
            .putString("area", area)
            .putFloat("depth", depth)
            .putInt("year", year)
            .putFloat("yield", yield)
            .putString("lat", lat.toString())
            .putString("lng", lng.toString())
            .apply()

        Toast.makeText(this, "Google Maps heatmap updated for the GPS cluster.", Toast.LENGTH_SHORT).show()
        showDashboard()
    }

    private fun loadSavedRecord() {
        if (!prefs.contains("depth")) return
        records.add(
            BorewellRecord(
                prefs.getString("area", "My area") ?: "My area",
                prefs.getFloat("depth", 105f),
                prefs.getInt("year", 2018),
                prefs.getFloat("yield", 2.4f),
                prefs.getString("lat", "12.9716")?.toDoubleOrNull() ?: 12.9716,
                prefs.getString("lng", "77.5946")?.toDoubleOrNull() ?: 77.5946
            )
        )
    }

    private fun refreshSummary() {
        val cluster = selectedCluster()
        statusText.text = clusterSummaryText(cluster)
        alertText.text = buildAlert(cluster)
    }

    private fun selectedCluster(): ClusterSummary {
        val lat = prefs.getString("lat", null)?.toDoubleOrNull()
        val lng = prefs.getString("lng", null)?.toDoubleOrNull()
        val key = if (lat != null && lng != null) {
            BorewellRecord("selected", 1f, 2024, 1f, lat, lng).clusterKey
        } else {
            records.last().clusterKey
        }
        return clusters().firstOrNull { it.key == key } ?: clusters().first()
    }

    private fun clusters(): List<ClusterSummary> {
        return records.groupBy { it.clusterKey }.map { ClusterSummary(it.key, it.value) }
    }

    private fun clusterSummaryText(cluster: ClusterSummary): String {
        return "Selected GPS cluster: ${cluster.records.size} reports, average depth ${cluster.averageDepth.roundToInt()} ft, average yield ${oneDecimal(cluster.averageYield)} in"
    }

    private fun buildAlert(cluster: ClusterSummary): String {
        return when {
            cluster.averageDepth >= 125f -> "Red alert: this GPS cluster has deep groundwater. Stop new borewells and start recharge work."
            cluster.averageYield <= 2f -> "Yellow alert: this GPS cluster has weak summer yield. Plan recharge before peak demand."
            else -> "Green status: this GPS cluster is stable. Continue monitoring and protect recharge zones."
        }
    }

    private fun guideStep(number: String, title: String, body: String): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, dp(2))
            addView(TextView(context).apply {
                text = number
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setBackgroundColor(colors.teal)
                textSize = 16f
            }, LinearLayout.LayoutParams(dp(34), dp(34)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(label(title, 16f, colors.ink, true))
                addView(label(body, 14f, colors.muted, false).withTop(dp(2)))
            }, LinearLayout.LayoutParams(0, wrap(), 1f).withMargins(dp(12), 0, 0, 0))
        }
    }

    private fun legend(): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(chip("Green healthy", colors.green))
            addView(chip("Yellow watch", colors.warning).withLeft(dp(8)))
            addView(chip("Red stress", colors.danger).withLeft(dp(8)))
        }
    }

    private fun chip(text: String, color: Int): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 12f
            setTextColor(color)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setBackgroundColor(Color.WHITE)
        }
    }

    private fun sectionTitle(text: String) = label(text, 19f, colors.ink, true)

    private fun info(text: String) = label(text, 14f, colors.muted, false).apply {
        setLineSpacing(3f, 1f)
    }

    private fun bullet(text: String) = label("- $text", 14f, colors.muted, false).withTop(dp(6))

    private fun input(hint: String, value: String, numeric: Boolean): EditText {
        return EditText(this).apply {
            this.hint = hint
            setText(value)
            textSize = 15f
            setSingleLine(true)
            setPadding(dp(12), 0, dp(12), 0)
            setBackgroundColor(Color.WHITE)
            inputType = if (numeric) {
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            }
        }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
    }

    private fun View.withTop(top: Int): View {
        layoutParams = LinearLayout.LayoutParams(match(), wrap()).withMargins(0, top, 0, 0)
        return this
    }

    private fun View.withLeft(left: Int): View {
        layoutParams = LinearLayout.LayoutParams(wrap(), wrap()).withMargins(left, 0, 0, 0)
        return this
    }

    private fun LinearLayout.LayoutParams.withMargins(left: Int, top: Int, right: Int, bottom: Int): LinearLayout.LayoutParams {
        setMargins(left, top, right, bottom)
        return this
    }

    private fun oneDecimal(value: Float): String = String.format("%.1f", value)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun match() = ViewGroup.LayoutParams.MATCH_PARENT

    private fun wrap() = ViewGroup.LayoutParams.WRAP_CONTENT
}

class GpsClusterHeatmapPanel(
    context: Context,
    private val records: List<BorewellRecord>,
    private val selectedClusterKey: String,
    private val colors: AppColors
) : LinearLayout(context), OnMapReadyCallback {
    private val mapView = MapView(context)
    private var googleMap: GoogleMap? = null
    private var heatmapOverlay: TileOverlay? = null

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.WHITE)
        addView(mapView, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(TextView(context).apply {
            text = "Google Maps heatmap uses weighted GPS cluster points"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(colors.muted)
            setPadding(8, 6, 8, 6)
        }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        mapView.onCreate(null)
        mapView.onStart()
        mapView.onResume()
        mapView.getMapAsync(this)
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        map.uiSettings.isZoomControlsEnabled = true
        map.uiSettings.isMapToolbarEnabled = true
        map.mapType = GoogleMap.MAP_TYPE_NORMAL
        renderHeatmap()
    }

    private fun renderHeatmap() {
        val map = googleMap ?: return
        val clusters = records.groupBy { it.clusterKey }.map { ClusterSummary(it.key, it.value) }
        val selected = clusters.firstOrNull { it.key == selectedClusterKey } ?: clusters.first()
        val weightedPoints = clusters.map { cluster ->
            WeightedLatLng(cluster.center, cluster.stress)
        }

        map.clear()
        heatmapOverlay?.remove()

        val gradient = Gradient(
            intArrayOf(Color.rgb(22, 163, 74), Color.rgb(217, 119, 6), Color.rgb(220, 38, 38)),
            floatArrayOf(0.2f, 0.6f, 1.0f)
        )
        val provider = HeatmapTileProvider.Builder()
            .weightedData(weightedPoints)
            .radius(45)
            .opacity(0.78)
            .gradient(gradient)
            .build()
        heatmapOverlay = map.addTileOverlay(TileOverlayOptions().tileProvider(provider))

        clusters.forEach { cluster ->
            val hue = when {
                cluster.averageDepth >= 125f || cluster.averageYield <= 1.8f -> BitmapDescriptorFactory.HUE_RED
                cluster.averageDepth >= 95f || cluster.averageYield <= 2.6f -> BitmapDescriptorFactory.HUE_ORANGE
                else -> BitmapDescriptorFactory.HUE_GREEN
            }
            map.addMarker(
                MarkerOptions()
                    .position(cluster.center)
                    .title("Avg depth: ${cluster.averageDepth.roundToInt()} ft")
                    .snippet("${cluster.records.size} reports, avg yield ${String.format("%.1f", cluster.averageYield)} in")
                    .icon(BitmapDescriptorFactory.defaultMarker(hue))
            )
        }

        map.animateCamera(CameraUpdateFactory.newLatLngZoom(selected.center, 13.5f))
    }

    fun onResume() = mapView.onResume()

    fun onPause() = mapView.onPause()

    fun onDestroy() = mapView.onDestroy()
}

class DepthScaleView(context: Context, private val averageDepth: Float) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(51, 65, 85)
        textSize = 22f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = width * 0.34f
        val top = 28f
        val bottom = height - 28f

        paint.strokeWidth = 12f
        paint.color = Color.rgb(22, 163, 74)
        canvas.drawLine(left, top, left, top + (bottom - top) * 0.35f, paint)
        paint.color = Color.rgb(217, 119, 6)
        canvas.drawLine(left, top + (bottom - top) * 0.35f, left, top + (bottom - top) * 0.68f, paint)
        paint.color = Color.rgb(220, 38, 38)
        canvas.drawLine(left, top + (bottom - top) * 0.68f, left, bottom, paint)

        paint.strokeWidth = 3f
        paint.color = Color.rgb(71, 85, 105)
        listOf(50 to 0.18f, 100 to 0.52f, 150 to 0.86f).forEach { tick ->
            val y = top + (bottom - top) * tick.second
            canvas.drawLine(left - 16f, y, left + 18f, y, paint)
            canvas.drawText("${tick.first} ft", left + 26f, y + 8f, textPaint)
        }

        val markerRatio = (averageDepth.coerceIn(30f, 170f) - 30f) / 140f
        val markerY = top + (bottom - top) * markerRatio
        paint.color = Color.rgb(15, 23, 42)
        canvas.drawCircle(left, markerY, 10f, paint)
        canvas.drawText("avg", left + 26f, markerY - 8f, textPaint)
    }
}

data class AppColors(
    val background: Int = Color.rgb(247, 250, 252),
    val ink: Int = Color.rgb(15, 23, 42),
    val muted: Int = Color.rgb(71, 85, 105),
    val teal: Int = Color.rgb(15, 118, 110),
    val green: Int = Color.rgb(22, 163, 74),
    val warning: Int = Color.rgb(217, 119, 6),
    val danger: Int = Color.rgb(220, 38, 38)
)
