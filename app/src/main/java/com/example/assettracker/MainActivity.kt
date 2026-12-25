package com.example.assettracker
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.assettracker.databinding.ActivityMainBinding
import com.example.assettracker.ui.MainViewModel
import com.example.assettracker.util.PreferencesManager
import kotlinx.coroutines.*
class MainActivity:AppCompatActivity() {
    private lateinit var binding:ActivityMainBinding
    private lateinit var prefs:PreferencesManager
    private val viewModel:MainViewModel by viewModels()
    private val locationPermission=registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result->
        if(result.values.any { it }) notificationThenStart() else toast("Conceda ubicación para iniciar seguimiento")
    }
    private val notificationPermission=registerForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.startForegroundTracking() }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState);binding=ActivityMainBinding.inflate(layoutInflater);setContentView(binding.root)
        prefs=PreferencesManager(this)
        val padding=(16*resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v,insets->
            val bars=insets.getInsets(WindowInsetsCompat.Type.systemBars());v.setPadding(padding+bars.left,padding+bars.top,padding+bars.right,padding+bars.bottom);insets
        }
        binding.etBaseUrl.isFocusable=false;binding.etBaseUrl.isClickable=false
        binding.btnSyncNow.setOnClickListener { viewModel.forceSyncNow();toast("Sincronización solicitada") }
        binding.btnStart.setOnClickListener { requestStart() }
        binding.btnStop.setOnClickListener { admin { viewModel.stopForegroundTracking() } }
        binding.btnSettings.setOnClickListener { admin { configure() } }
        binding.btnPermissions.setOnClickListener {
            AlertDialog.Builder(this).setTitle("Ubicación después de reiniciar")
                .setMessage("En Permisos → Ubicación, active ubicación precisa y Permitir todo el tiempo. Esto permite reanudar el seguimiento después del reinicio y primer desbloqueo.")
                .setPositiveButton("Abrir Ajustes") { _,_->startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName"))) }
                .setNegativeButton("Cerrar",null).show()
        }
        binding.btnBattery.setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:$packageName"))) }
                .onFailure { toast("Revise manualmente Ajustes → Batería → AssetTracker") }
        }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.uiState.collect { s->
            binding.tvDeviceModel.text="Modelo: ${s.deviceModel}";binding.tvDeviceId.text="ID Dispositivo: ${s.deviceId}"
            binding.tvDeviceId.setTextIsSelectable(true)
            binding.tvAndroidVersion.text=s.androidVersion
            binding.tvLatitude.text=if(s.hasLocationData) "Latitud: %.6f".format(s.latitude) else "Latitud: -"
            binding.tvLongitude.text=if(s.hasLocationData) "Longitud: %.6f".format(s.longitude) else "Longitud: -"
            binding.tvAccuracy.text=if(s.hasLocationData) "Precisión: %.1f m".format(s.accuracyMeters) else "Precisión: -"
            binding.tvSpeed.text="Velocidad: %.1f km/h".format(s.speedKmh)
            binding.tvProvider.text="Proveedor: ${s.provider}";binding.tvLastUpdate.text="Captura: ${s.lastUpdateTime}"
            binding.tvTrackingBadge.text=s.status
            binding.tvTrackingBadge.setTextColor(android.graphics.Color.parseColor(if(s.status.startsWith("Seguimiento activo")) "#166534" else "#92400E"))
            binding.tvTrackingBadge.setBackgroundColor(android.graphics.Color.parseColor(if(s.status.startsWith("Seguimiento activo")) "#DCFCE7" else "#FEF3C7"))
            binding.tvBattery.text="Batería: ${s.batteryPercentage}%";binding.tvCharging.text="Cargando: ${if(s.isCharging) "Sí" else "No"}"
            binding.tvNetworkType.text="Red local: ${s.networkType}"
            binding.tvUnsyncedCount.text="Pendientes: ${s.unsyncedCount}";binding.tvTotalCount.text="Total local: ${s.totalRecordsCount}"
            binding.tvSyncStatus.text="${s.syncStatus}\nÚltimo contacto confirmado: ${s.lastSync}"
            binding.tvAlgorithmStatus.text="Perfil automático: ${s.profile}\nCaptura offline y sincronización al recuperar red"
            binding.tvAppVersionTag.text="APK: ${s.appBuildTag}";binding.etBaseUrl.setText(s.baseUrl)
            binding.btnStart.isEnabled=!s.isTrackingActive;binding.btnStop.isEnabled=s.isTrackingActive && !prefs.managedConfiguration
        } } }
        if(prefs.isTrackingEnabled) requestStart()
    }
    override fun onResume() { super.onResume();viewModel.refreshSystemStatus() }
    private fun requestStart() {
        if(prefs.managedConfiguration && !prefs.isTrackingEnabled) { toast("Seguimiento deshabilitado por la administración");return }
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED)
            locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))
        else notificationThenStart()
    }
    private fun notificationThenStart() {
        if(Build.VERSION.SDK_INT>=33 && ContextCompat.checkSelfPermission(this,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else viewModel.startForegroundTracking()
    }
    private fun admin(action:()->Unit) {
        if(prefs.managedConfiguration) { toast("Configuración gestionada por la empresa");return }
        if(!prefs.hasAdminPin) { action();return }
        val input=EditText(this).apply { inputType=InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD;hint="PIN de administración" }
        AlertDialog.Builder(this).setTitle("Administración").setView(input).setNegativeButton("Cancelar",null)
            .setPositiveButton("Continuar") { _,_-> lifecycleScope.launch {
                val valid=withContext(Dispatchers.IO) { prefs.checkAdminPin(input.text.toString()) }
                if(valid) action() else toast("PIN incorrecto o bloqueo temporal de 60 segundos")
            } }.show()
    }
    private fun configure() {
        val form=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setPadding(32,8,32,8) }
        fun field(hintText:String,secret:Boolean=false)=EditText(this).apply {
            hint=hintText;inputType=if(secret) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_CLASS_TEXT
            form.addView(this)
        }
        val url=field("Servidor HTTPS (HTTP solo en debug)").apply { setText(prefs.baseUrl) }
        val token=field("Credencial del dispositivo (vacío = conservar)",true)
        val pin=field(if(prefs.hasAdminPin) "Nuevo PIN opcional (6–12 dígitos)" else "Crear PIN de administración (6–12 dígitos)",true)
        val confirm=field("Repetir nuevo PIN",true)
        val dialog=AlertDialog.Builder(this).setTitle("Conectar con el servidor")
            .setMessage("Genere una credencial en el dashboard usando el ID de este equipo. El PIN protege los ajustes locales.")
            .setView(form).setPositiveButton("Guardar",null).setNegativeButton("Cancelar",null).create()
        dialog.setOnShowListener { dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val newUrl=url.text.toString();val newToken=token.text.toString().trim();val newPin=pin.text.toString()
            lifecycleScope.launch {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=false
                try {
                    val normalized=PreferencesManager.normalizeUrl(newUrl)
                    require(prefs.hasAdminPin || newPin.isNotEmpty()) { "Cree un PIN" }
                    require(newPin.isEmpty() || (newPin.matches(Regex("[0-9]{6,12}")) && newPin==confirm.text.toString())) { "El PIN debe coincidir y tener entre 6 y 12 dígitos" }
                    require(newToken.isNotEmpty() || prefs.deviceToken.isNotBlank()) { "Ingrese la credencial generada en el dashboard" }
                    require(normalized==prefs.baseUrl || newToken.isNotEmpty()) { "Al cambiar servidor, ingrese su nueva credencial" }
                    withContext(Dispatchers.IO) {
                        if(newPin.isNotEmpty()) prefs.setAdminPin(newPin)
                        if(newToken.isNotEmpty()) prefs.deviceToken=newToken
                        prefs.baseUrl=normalized
                    }
                    viewModel.forceSyncNow();viewModel.refreshSystemStatus();dialog.dismiss();toast("Configuración guardada")
                } catch(e:Exception) { toast(e.message ?: "No se pudo guardar configuración");dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=true }
            }
        } };dialog.show()
    }
    private fun toast(text:String) { Toast.makeText(this,text,Toast.LENGTH_LONG).show() }
}
