package com.example.rfid_basico.rfid

import android.content.Context
import android.util.Log
import com.example.rfid_basico.MainActivity
import com.example.rfid_basico.ScanConnectionEnum
import com.zebra.rfid.api3.*
import java.util.*
import kotlin.io.reader

class RFIDReaderInterface(private val listener: IRFIDReaderListener) : RfidEventsListener {

    private val TAG: String = RFIDReaderInterface::class.java.simpleName

    private lateinit var readers: Readers
    private var availableRFIDReaderList: ArrayList<ReaderDevice>? = null
    private var readerDevice: ReaderDevice? = null

    fun connect(context: Context, scanConnectionMode: ScanConnectionEnum): Boolean {
        readers = Readers(context, ENUM_TRANSPORT.ALL)

        return try {
            availableRFIDReaderList = readers.GetAvailableRFIDReaderList()
            if (!availableRFIDReaderList.isNullOrEmpty()) {
                readerDevice = availableRFIDReaderList!![0]
                val reader = readerDevice!!.rfidReader
                if (!reader.isConnected) {
                    Log.d(TAG, "RFID conectando...")
                    reader.connect()
                    MyRFIDReaderSingleton.initialize(reader)
                    configureReader(scanConnectionMode)
                    Log.d(TAG, "RFID conectado!")
                } else {
                    MyRFIDReaderSingleton.initialize(reader)
                }
                true
            } else {
                Log.d(TAG, "Nenhum leitor RFID disponível")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao conectar RFID: ${e.message}", e)
            false
        }
    }

    private fun configureReader(scanConnectionMode: ScanConnectionEnum) {
        val reader = MyRFIDReaderSingleton.reader

        if (reader.isConnected) {
            val triggerInfo = TriggerInfo().apply {
                StartTrigger.triggerType = START_TRIGGER_TYPE.START_TRIGGER_TYPE_IMMEDIATE
                StopTrigger.triggerType = STOP_TRIGGER_TYPE.STOP_TRIGGER_TYPE_IMMEDIATE
            }

            try {
                reader.Events.apply {
                    addEventsListener(this@RFIDReaderInterface)
                    setHandheldEvent(true)
                    setTagReadEvent(true)
                    setAttachTagDataWithReadEvent(false)
                }

                reader.Config.apply {
                    startTrigger = triggerInfo.StartTrigger
                    stopTrigger = triggerInfo.StopTrigger
                    setKeylayoutType(
                        if (scanConnectionMode == ScanConnectionEnum.RFID)
                            ENUM_KEYLAYOUT_TYPE.UPPER_TRIGGER_FOR_RFID
                        else
                            ENUM_KEYLAYOUT_TYPE.UPPER_TRIGGER_FOR_SLED_SCAN
                    )
                }

            } catch (e: Exception) {
                Log.e(TAG, "Erro ao configurar leitor: ${e.message}", e)
            }
        }
    }

    override fun eventStatusNotify(rfidStatusEvents: RfidStatusEvents) {
        val reader = MyRFIDReaderSingleton.reader
        Log.d(TAG, "Status: ${rfidStatusEvents.StatusEventData.statusEventType}")
        val triggerEvent = rfidStatusEvents.StatusEventData.HandheldTriggerEventData.handheldEvent

        try {
            when (triggerEvent) {
                HANDHELD_TRIGGER_EVENT_TYPE.HANDHELD_TRIGGER_PRESSED -> {
                    val ta = TagAccess()
                    val sequence = ta.Sequence(ta)
                    val memoryBanks = arrayOf(
                        MEMORY_BANK.MEMORY_BANK_EPC,
                        MEMORY_BANK.MEMORY_BANK_TID,
                        MEMORY_BANK.MEMORY_BANK_USER
                    )

                    for (bank in memoryBanks) {
                        val op = sequence.Operation().apply {
                            accessOperationCode = ACCESS_OPERATION_CODE.ACCESS_OPERATION_READ
                            ReadAccessParams.memoryBank = bank
                        }
                        reader.Actions.TagAccess.OperationSequence.add(op)
                    }

                    reader.Actions.TagAccess.OperationSequence.performSequence()
                }

                HANDHELD_TRIGGER_EVENT_TYPE.HANDHELD_TRIGGER_RELEASED -> {
                    reader.Actions.TagAccess.OperationSequence.stopSequence()
                }

                else -> {}
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro durante evento de gatilho: ${e.message}", e)
        }
    }

    override fun eventReadNotify(e: RfidReadEvents) {
        val reader = MyRFIDReaderSingleton.reader
        val readTags = reader.Actions.getReadTags(100)
        if (readTags != null) {
            val tagList = readTags.toList()
            val grouped = tagList.groupBy { it.tagID }

            for ((_, tagValues) in grouped) {
                var epc = ""
                var tid = ""
                var usr = ""

                for (tagData in tagValues) {
                    if (tagData.opCode == ACCESS_OPERATION_CODE.ACCESS_OPERATION_READ) {
                        when (tagData.memoryBank.ordinal) {
                            MEMORY_BANK.MEMORY_BANK_EPC.ordinal -> epc = getMemBankData(tagData.memoryBankData, tagData.opStatus)
                            MEMORY_BANK.MEMORY_BANK_TID.ordinal -> tid = getMemBankData(tagData.memoryBankData, tagData.opStatus)
                            MEMORY_BANK.MEMORY_BANK_USER.ordinal -> usr = getMemBankData(tagData.memoryBankData, tagData.opStatus)
                        }
                    }
                }

                listener.newTagRead(epc)
            }

        }
    }

    private fun getMemBankData(memoryBankData: String?, opStatus: ACCESS_OPERATION_STATUS): String {
        return if (opStatus != ACCESS_OPERATION_STATUS.ACCESS_SUCCESS) {
            opStatus.toString()
        } else {
            memoryBankData ?: ""
        }
    }

    fun onDestroy() {
        try {
            if (MyRFIDReaderSingleton.isInitialized()) {
                val reader = MyRFIDReaderSingleton.reader
                reader.Events?.removeEventsListener(this)
                if (reader.isConnected) {
                    reader.disconnect()
                }
                reader.Dispose()
            }
            readers.Dispose()
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao liberar recursos do leitor RFID", e)
        }
    }
}