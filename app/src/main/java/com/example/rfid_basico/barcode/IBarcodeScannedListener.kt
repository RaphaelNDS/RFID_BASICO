package com.example.rfid_basico.barcode

interface IBarcodeScannedListener {
    fun newBarcodeScanned(barcode : String?)
}