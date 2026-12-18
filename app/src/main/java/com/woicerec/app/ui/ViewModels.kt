package com.woicerec.app.ui

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import com.woicerec.app.WoiceRecApp

/** Acceso a la app desde las fábricas de ViewModel. */
fun CreationExtras.app(): WoiceRecApp = this[APPLICATION_KEY] as WoiceRecApp
