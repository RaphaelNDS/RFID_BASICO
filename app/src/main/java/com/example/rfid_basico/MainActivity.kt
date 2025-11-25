package com.example.rfid_basico

import android.Manifest
import android.app.AlertDialog
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.rfid_basico.barcode.BarcodeScannerInterface
import com.example.rfid_basico.barcode.IBarcodeScannedListener
import com.example.rfid_basico.barcode.TerminalScanDWInterface
import com.example.rfid_basico.rfid.IRFIDReaderListener
import com.example.rfid_basico.rfid.RFIDReaderInterface
import kotlin.collections.get
import kotlin.compareTo


class MainActivity : AppCompatActivity(), IBarcodeScannedListener, IRFIDReaderListener {

    private val TAG: String = MainActivity::class.java.simpleName
    private val BLUETOOTH_PERMISSION_REQUEST_CODE = 100
    private val ACCESS_FINE_LOCATION_REQUEST_CODE = 99

    private lateinit var progressBar: ProgressBar
    private lateinit var listViewRFID: ListView
    private lateinit var listViewBarcodes: ListView
    private lateinit var radioBtnGroup: RadioGroup

    private var scanConnectionMode: ScanConnectionEnum = ScanConnectionEnum.RFID
    private var isDWRegistered: Boolean = false
    private var barcodeList: MutableList<String> = mutableListOf()
    private var tagsList: MutableList<String> = mutableListOf()

    private lateinit var tagsListAdapter: ArrayAdapter<String>
    private lateinit var barcodeListAdapter: ArrayAdapter<String>


    private val dataWedgeReceiver = object : BroadcastReceiver() {

        override fun onReceive(context: Context?, intent: Intent) {
            val action = intent.action
            if (action == "com.example.rfid_basico.ACTION") {
                val decodedData: String? = intent.getStringExtra("com.symbol.datawedge.data_string")
                this@MainActivity.newBarcodeScanned(decodedData)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)


        progressBar = findViewById(R.id.progressBar)
        listViewRFID = findViewById(R.id.listViewRFID)
        listViewBarcodes = findViewById(R.id.listViewBarcodes)
        radioBtnGroup = findViewById(R.id.radioGroup)

        tagsListAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, tagsList)
        listViewRFID.adapter = tagsListAdapter

        barcodeListAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, barcodeList)
        listViewBarcodes.adapter = barcodeListAdapter

        radioBtnGroup.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.radiobtn_sled -> scanConnectionMode = ScanConnectionEnum.RFID
                R.id.radiobtn_terminal -> scanConnectionMode = ScanConnectionEnum.SCANNER
            }

            dispose()
            configureDevice()
        }

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                ACCESS_FINE_LOCATION_REQUEST_CODE
            );
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_CONNECT
                )
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.BLUETOOTH_CONNECT
                    ),
                    BLUETOOTH_PERMISSION_REQUEST_CODE
                )
            } else {
                configureDevice()
            }
        } else {
            configureDevice()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String?>,
        grantResults: IntArray
    ) {
        if (requestCode == BLUETOOTH_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                configureDevice()
            } else {
                Toast.makeText(this, "Permissão Bluetooth não concedida", Toast.LENGTH_SHORT).show()
            }
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    private fun configureDevice() {
        if (scanConnectionMode == ScanConnectionEnum.RFID) {
            Thread { configureRFID() }.start()
        } else {

            if (scannerInterface == null)
                scannerInterface = BarcodeScannerInterface(this)

            val dwConf = TerminalScanDWInterface(applicationContext)
            dwConf.configure()

            registerReceivers()

            val availableScannerList = scannerInterface!!.getAvailableScanners(applicationContext)
            if (availableScannerList.size > 1) {
                val items = availableScannerList.map { it.scannerName }.toTypedArray()
                var checkedItem = 0

                val dialog = AlertDialog.Builder(this)
                    .setTitle("Escolha o Scanner")
                    .setSingleChoiceItems(items, checkedItem) { _, which -> checkedItem = which }
                    .setPositiveButton("Conectado") { _, _ ->
                        configureScanner(availableScannerList[checkedItem].scannerID)
                    }

                val alert = dialog.create()
                alert.setCanceledOnTouchOutside(false)
                alert.show()
            } else if (availableScannerList.isNotEmpty()) {
                configureScanner(availableScannerList.first().scannerID)
            } else {
                progressBar.visibility = ProgressBar.GONE
                Toast.makeText(applicationContext, "SCANNER CONECTADO", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun configureScanner(scannerID: Int) {
        Thread {
            progressBar.visibility = ProgressBar.VISIBLE
            val connectScannerResult =
                scannerInterface!!.connectToScanner(scannerID)

            runOnUiThread {
                Toast.makeText(
                    applicationContext,
                    if (connectScannerResult) "Scanner conectado!" else "Erro de conexão com Scanner!",
                    Toast.LENGTH_LONG
                ).show()
            }

            // RFID
            configureRFID()
        }.start()
    }

    private fun configureRFID() {
        if (rfidInterface == null)
            rfidInterface = RFIDReaderInterface(this)

        var connectRFIDResult = rfidInterface!!.connect(applicationContext, scanConnectionMode)

        runOnUiThread {
            progressBar.visibility = ProgressBar.GONE
            Toast.makeText(
                applicationContext,
                if (connectRFIDResult) "RFID foi conectado !" else "Erro de conexão com RFID",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    private fun registerReceivers() {
        val filter = IntentFilter()
        filter.addAction("com.symbol.datawedge.api.NOTIFICATION_ACTION")
        filter.addAction("com.symbol.datawedge.api.RESULT_ACTION")
        filter.addCategory(Intent.CATEGORY_DEFAULT)

        filter.addAction("$packageName.ACTION")
        filter.addAction("$packageName.service.ACTION")
        registerReceiver(dataWedgeReceiver, filter)
        isDWRegistered = true
    }

    override fun newBarcodeScanned(barcode: String?) {
        runOnUiThread {
            barcode?.let {
                barcodeList.add(0, it)
                barcodeListAdapter.notifyDataSetChanged()
            }
        }
    }

    override fun newTagRead(epc: String?) {
        runOnUiThread {
            epc?.let {
                tagsList.add(0, it)
                tagsListAdapter.notifyDataSetChanged()
            }
        }
    }


    override fun onDestroy() {
        super.onDestroy()
        dispose()
    }

    private fun dispose() {
        try {
            if (isDWRegistered)
                unregisterReceiver(dataWedgeReceiver)

            isDWRegistered = false

            if (rfidInterface != null) {
                rfidInterface!!.onDestroy()
            }
            if (scannerInterface != null) {
                scannerInterface!!.onDestroy()
            }
        } catch (ex: Exception) {
        }
    }

    companion object {
        private var rfidInterface: RFIDReaderInterface? = null
        private var scannerInterface: BarcodeScannerInterface? = null
    }
}
