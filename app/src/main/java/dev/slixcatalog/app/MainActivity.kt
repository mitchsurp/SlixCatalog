package dev.slixcatalog.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import dev.slixcatalog.app.nfc.NfcSessionManager
import dev.slixcatalog.app.ui.SlixCatalogNavApp
import dev.slixcatalog.app.ui.SlixCatalogViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: SlixCatalogViewModel by viewModels()
    private lateinit var nfcSessionManager: NfcSessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        nfcSessionManager = NfcSessionManager(this)

        setContent {
            SlixCatalogNavApp(
                viewModel = viewModel,
                nfcSessionManager = nfcSessionManager,
            )
        }
    }

    override fun onPause() {
        super.onPause()
        nfcSessionManager.disableReaderMode()
    }
}
