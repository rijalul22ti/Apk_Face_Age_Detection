package com.example.agedetection

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var viewFinder: PreviewView
    private lateinit var cameraExecutor: ExecutorService
    private var imageCapture: ImageCapture? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        viewFinder = findViewById(R.id.viewFinder)
        cameraExecutor = Executors.newSingleThreadExecutor()

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Setup tombol back
        findViewById<ImageView>(R.id.btnBack)?.setOnClickListener {
            finish()
        }

        // Setup tombol tangkap manual (Sesuaikan ID btnCapture dengan XML Anda)
        findViewById<Button>(R.id.btnCapture)?.setOnClickListener {
            takePhotoManual()
        }

        if (allPermissionsGranted()) {
            startCamera()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

            // 1. Preview UseCase
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(viewFinder.surfaceProvider)
            }

            // 2. ImageCapture UseCase (Menggantikan ImageAnalysis MediaPipe)
            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            // Gunakan kamera depan
            val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

            try {
                cameraProvider.unbindAll()
                // Bind preview dan imageCapture ke lifecycle activity
                cameraProvider.bindToLifecycle(
                    this, cameraSelector, preview, imageCapture
                )
            } catch (xc: Exception) {
                Log.e("CameraX", "Gagal memuat kamera", xc)
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhotoManual() {
        val imageCapture = imageCapture ?: return

        // Tangkap gambar ke dalam memori (In-Memory Buffer)
        imageCapture.takePicture(
            cameraExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val rotationDegrees = image.imageInfo.rotationDegrees

                        // Konversi ImageProxy ke Bitmap Android standard
                        val rawBitmap = imageToBitmap(image)

                        if (rawBitmap != null) {
                            // Perbaiki rotasi dan mirror karena menggunakan kamera depan
                            val correctedBitmap = rotateAndMirrorBitmap(rawBitmap, rotationDegrees)

                            // Kompresi bitmap menjadi byte array (JPEG)
                            val stream = ByteArrayOutputStream()
                            correctedBitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
                            val byteArray = stream.toByteArray()

                            // Kirim ke ResultActivity
                            val intent = Intent(this@MainActivity, ResultActivity::class.java).apply {
                                putExtra("EXTRA_IMAGE_BYTES", byteArray)
                            }
                            startActivity(intent)
                            finish()
                        } else {
                            showToastOnMainThread("Gagal memproses gambar")
                        }
                    } catch (e: Exception) {
                        Log.e("CameraX", "Error pemrosesan foto", e)
                        showToastOnMainThread("Terjadi kesalahan saat memproses foto")
                    } finally {
                        image.close()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e("CameraX", "Gagal mengambil foto: ${exception.message}", exception)
                    showToastOnMainThread("Gagal mengambil foto manual")
                }
            }
        )
    }

    private fun imageToBitmap(image: ImageProxy): Bitmap? {
        val planeProxy = image.planes[0]
        val buffer = planeProxy.buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun rotateAndMirrorBitmap(source: Bitmap, rotationDegrees: Int): Bitmap {
        val matrix = android.graphics.Matrix()
        matrix.postRotate(rotationDegrees.toFloat())
        // Mirroring horizontal khusus untuk kamera depan agar hasil natural
        matrix.postScale(-1f, 1f, source.width / 2f, source.height / 2f)
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun showToastOnMainThread(message: String) {
        runOnUiThread {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) startCamera() else Toast.makeText(
            this,
            "Izin kamera ditolak",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun allPermissionsGranted() = ContextCompat.checkSelfPermission(
        baseContext, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}
