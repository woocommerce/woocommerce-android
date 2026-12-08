package com.woocommerce.android.ui.woopos.root

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.woocommerce.android.ui.woopos.roles.lock.WooPosRestorePOS
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Receives taps from outside the app (notifications, widgets, shortcuts) in the app task, so a protected POS
 * session can ignore them instead of letting their task flags clear the register.
 */
@AndroidEntryPoint
class WooPosEntryActivity : ComponentActivity() {
    @Inject lateinit var restorePOS: WooPosRestorePOS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = unwrap(this, intent)
        if (savedInstanceState != null || target == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            if (!WooPosActivity.admitEntry(this@WooPosEntryActivity, restorePOS)) return@launch
            // Finishing first lets a singleTop target already on top receive the tap as a new intent.
            finish()
            startActivity(target)
        }
    }

    companion object {
        private const val EXTRA_TARGET_CLASS = "woo_pos_entry_target_class"
        private const val EXTRA_TARGET_FLAGS = "woo_pos_entry_target_flags"

        // Shortcut extras must stay primitive, so the target is stored by class name and flags.
        fun wrap(context: Context, target: Intent): Intent = Intent(target).apply {
            setClass(context, WooPosEntryActivity::class.java)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_TARGET_CLASS, requireNotNull(target.component).className)
            putExtra(EXTRA_TARGET_FLAGS, target.flags)
        }

        internal fun unwrap(context: Context, entry: Intent): Intent? {
            val targetClass = entry.getStringExtra(EXTRA_TARGET_CLASS) ?: return null
            return Intent(entry).apply {
                setClassName(context, targetClass)
                flags = entry.getIntExtra(EXTRA_TARGET_FLAGS, 0)
                removeExtra(EXTRA_TARGET_CLASS)
                removeExtra(EXTRA_TARGET_FLAGS)
            }
        }
    }
}
