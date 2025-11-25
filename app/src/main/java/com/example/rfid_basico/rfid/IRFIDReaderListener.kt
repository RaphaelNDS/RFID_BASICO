package com.example.rfid_basico.rfid

interface IRFIDReaderListener {
    fun newTagRead(epc : String?)
}