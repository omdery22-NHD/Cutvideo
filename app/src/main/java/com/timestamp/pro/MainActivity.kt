package com.timestamp.pro

import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.util.Locale

@UnstableApi
class MainActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private var selectedUri: Uri? = null
    private var isVideo = false

    private lateinit var sensorHelper: SensorHelper
    private lateinit var exporter: MediaExporter
    private lateinit var licenseManager: LicenseManager

    private val pickMedia = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        selectedUri = uri
        val mime = contentResolver.getType(uri) ?: ""
        isVideo = mime.startsWith("video")

        val playerView = findViewById<PlayerView>(R.id.playerView)
        val imagePreview = findViewById<ImageView>(R.id.imagePreview)
        val tvStatus = findViewById<TextView>(R.id.tvStatus)

        if (isVideo) {
            imagePreview.visibility = View.GONE
            playerView.visibility = View.VISIBLE
            player?.release()
            player = ExoPlayer.Builder(this).build().also { exo ->
                playerView.player = exo
                exo.setMediaItem(MediaItem.fromUri(uri))
                exo.prepare()
                exo.playWhenReady = true
            }
            tvStatus.text = "Video dimuat. Atur crop & durasi lalu Export MP4."
        } else {
            player?.pause()
            playerView.visibility = View.GONE
            imagePreview.visibility = View.VISIBLE
            imagePreview.setImageURI(uri)
            tvStatus.text = "Foto dimuat. Atur crop lalu Export PNG."
        }
        refreshTimestampPreview()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        licenseManager = LicenseManager(this)
        sensorHelper = SensorHelper(this).also { it.start() }
        exporter = MediaExporter(this)

        val spPosition = findViewById<Spinner>(R.id.spPosition)
        val corners = StampCorner.entries.map { it.name }
        spPosition.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, corners)

        findViewById<Button>(R.id.btnPickMedia).setOnClickListener {
            pickMedia.launch("*/*")
        }

        findViewById<Button>(R.id.btnExport).setOnClickListener {
            if (!licenseManager.isAuthorized()) {
                findViewById<TextView>(R.id.tvStatus).text = "Lisensi tidak aktif (${licenseManager.deviceId()})"
                return@setOnClickListener
            }
            val uri = selectedUri ?: return@setOnClickListener
            val cropView = findViewById<CropOverlayView>(R.id.cropOverlay)
            val stamp = currentStampConfig()
            val tvStatus = findViewById<TextView>(R.id.tvStatus)

            refreshTimestampPreview()
            if (!isVideo) {
                val out = exporter.exportPhoto(uri, cropView.cropRect, stamp)
                tvStatus.text = if (out != null) "Foto tersimpan: $out" else "Gagal export foto"
                return@setOnClickListener
            }

            val startSec = findViewById<EditText>(R.id.etStartSec).text.toString().toDoubleOrNull() ?: 0.0
            val endSec = findViewById<EditText>(R.id.etEndSec).text.toString().toDoubleOrNull() ?: 10.0
            tvStatus.text = "Export MP4 native sedang berjalan..."

            exporter.exportVideo(uri, cropView.cropRect, startSec, endSec, stamp) { res ->
                runOnUiThread {
                    tvStatus.text = res.fold(
                        onSuccess = { "Selesai! MP4 mulus tersimpan di galeri." },
                        onFailure = { "Error export: ${it.message}" }
                    )
                }
            }
        }
    }

    private fun currentStampConfig(): TimestampConfig {
        val enabled = findViewById<CheckBox>(R.id.cbTimestampEnabled).isChecked
        val dt = findViewById<EditText>(R.id.etFakeDateTime).text.toString()
        val addr = findViewById<EditText>(R.id.etAddress).text.toString()
        val posName = findViewById<Spinner>(R.id.spPosition).selectedItem?.toString() ?: StampCorner.BOTTOM_RIGHT.name
        return TimestampConfig(
            enabled = enabled,
            dateTimeText = dt,
            addressText = addr,
            lat = sensorHelper.lat,
            lon = sensorHelper.lon,
            speedKmh = sensorHelper.speedKmh,
            corner = StampCorner.valueOf(posName)
        )
    }

    private fun refreshTimestampPreview() {
        val cfg = currentStampConfig()
        val tv = findViewById<TextView>(R.id.tvTimestampPreview)
        tv.visibility = if (cfg.enabled && selectedUri != null) View.VISIBLE else View.GONE
        val params = tv.layoutParams as FrameLayout.LayoutParams
        params.gravity = when (cfg.corner) {
            StampCorner.BOTTOM_RIGHT -> Gravity.BOTTOM or Gravity.END
            StampCorner.BOTTOM_LEFT -> Gravity.BOTTOM or Gravity.START
            StampCorner.TOP_RIGHT -> Gravity.TOP or Gravity.END
            StampCorner.TOP_LEFT -> Gravity.TOP or Gravity.START
        }
        tv.layoutParams = params
        val latStr = String.format(Locale.US, "%.4f", cfg.lat)
        val lonStr = String.format(Locale.US, "%.4f", cfg.lon)
        tv.text = "${cfg.addressText}\n$latStr, $lonStr"
    }

    override fun onDestroy() {
        sensorHelper.stop()
        player?.release()
        super.onDestroy()
    }
}
