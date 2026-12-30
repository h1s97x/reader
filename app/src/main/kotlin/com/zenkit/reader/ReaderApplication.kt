package com.zenkit.reader

import android.app.Application
import com.zenkit.reader.data.AppContainer

class ReaderApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
