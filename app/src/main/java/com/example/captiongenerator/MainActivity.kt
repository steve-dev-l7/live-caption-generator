package com.example.captiongenerator

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import com.example.captiongenerator.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startListening()
        } else {
            Snackbar.make(binding.root, "Microphone permission required!", Snackbar.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupLanguageSpinners()
        setupButtons()
        observeState()
    }

    private fun setupLanguageSpinners() {
        val langNames = TranslationManager.LANGUAGES.map { it.displayName }

        val sourceAdapter = ArrayAdapter(this, R.layout.spinner_item, langNames)
        sourceAdapter.setDropDownViewResource(R.layout.spinner_dropdown_item)
        binding.spinnerSource.adapter = sourceAdapter

        binding.spinnerSource.setSelection(TranslationManager.LANGUAGES.indexOf(viewModel.uiState.value.sourceLang))

        binding.spinnerSource.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) {
                val selectedLang = TranslationManager.LANGUAGES[pos]
                if (selectedLang != viewModel.uiState.value.sourceLang) {
                    viewModel.setSourceLanguage(selectedLang)
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }

        val targetAdapter = ArrayAdapter(this, R.layout.spinner_item, langNames)
        targetAdapter.setDropDownViewResource(R.layout.spinner_dropdown_item)
        binding.spinnerTarget.adapter = targetAdapter

        binding.spinnerTarget.setSelection(TranslationManager.LANGUAGES.indexOf(viewModel.uiState.value.targetLang))

        binding.spinnerTarget.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) {
                val selectedLang = TranslationManager.LANGUAGES[pos]
                if (selectedLang != viewModel.uiState.value.targetLang) {
                    viewModel.setTargetLanguage(selectedLang)
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }
    }

    private fun setupButtons() {
        binding.btnListen.setOnClickListener {
            if (viewModel.uiState.value.isListening) {
                viewModel.stopListening()
            } else {
                checkPermissionAndListen()
            }
        }

        binding.btnClear.setOnClickListener {
            viewModel.clearCaptions()
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            viewModel.uiState.collect { state ->

                // Update listen button
                binding.btnListen.text = if (state.isListening) "⏹ Stop" else "🎙 Listen"
                binding.btnListen.isSelected = state.isListening
                binding.micPulse.visibility = if (state.isListening) View.VISIBLE else View.GONE

                // Update language labels
                binding.tvSourceLabel.text = state.sourceLang.displayName.uppercase()
                binding.tvTargetLabel.text = state.targetLang.displayName.uppercase()

                // Model downloading indicator
                binding.tvDownloading.visibility =
                    if (state.modelDownloading) View.VISIBLE else View.GONE

                // Build continuous original text (all finals + current partial)
                val originalLines = StringBuilder()
                for (caption in state.captions) {
                    originalLines.append(caption.original)
                    originalLines.append(" ")
                }
                state.partialCaption?.let {
                    originalLines.append(it.original)
                }
                binding.tvLiveOriginal.text = originalLines.toString().trim()

                // Build continuous translated text
                val translatedLines = StringBuilder()
                for (caption in state.captions) {
                    translatedLines.append(caption.translated)
                    translatedLines.append(" ")
                }
                state.partialCaption?.let {
                    if (it.translated.isNotEmpty()) {
                        translatedLines.append(it.translated)
                    }
                }
                binding.tvLiveTranslated.text = translatedLines.toString().trim()

                // Show/hide empty state vs caption areas
                val hasContent = state.captions.isNotEmpty() || state.partialCaption != null
                binding.tvEmpty.visibility = if (hasContent) View.GONE else View.VISIBLE
                binding.topCaptionArea.visibility = if (hasContent) View.VISIBLE else View.INVISIBLE
                binding.bottomCaptionArea.visibility = if (hasContent) View.VISIBLE else View.INVISIBLE

                // Error
                state.error?.let { msg ->
                    Snackbar.make(binding.root, msg, Snackbar.LENGTH_SHORT).show()
                    viewModel.clearError()
                }
            }
        }
    }

    private fun checkPermissionAndListen() {
        when {
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED -> viewModel.startListening()

            shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) -> {
                Snackbar.make(
                    binding.root,
                    "Microphone access is needed to listen and caption",
                    Snackbar.LENGTH_INDEFINITE
                ).setAction("Grant") {
                    requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }.show()
            }

            else -> requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        viewModel.stopListening()
    }
}