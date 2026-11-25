package cz.druheoci

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import cz.druheoci.flow.MainViewModel

/**
 * ViewModel žije na úrovni aplikace (ne aktivity): sdílí ho MainActivity i služba na pozadí
 * (service/DruheOciService), takže ťuknutí na brýle funguje i po zavření obrazovky.
 * Wearables.initialize se volá v MainActivity až po udělení BLUETOOTH_CONNECT (jako v oficiální ukázce).
 */
class DruheOciApp : Application(), ViewModelStoreOwner {
  override val viewModelStore: ViewModelStore = ViewModelStore()

  val vm: MainViewModel by lazy {
    ViewModelProvider(this, ViewModelProvider.AndroidViewModelFactory.getInstance(this))[MainViewModel::class.java]
  }
}
