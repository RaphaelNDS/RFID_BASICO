package com.example.rfid_basico.rfid

import com.zebra.rfid.api3.RFIDReader

object MyRFIDReaderSingleton {
    private var _reader: RFIDReader? = null
    val reader: RFIDReader
        get() = _reader ?: throw IllegalStateException("RFIDReader não foi inicializado")

    fun initialize(reader: RFIDReader) {
        _reader = reader
    }

    fun isInitialized(): Boolean {
        return _reader != null
    }
}