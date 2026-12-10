package com.woocommerce.android.ui.woopos.root

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.ui.woopos.roles.lock.WooPosShouldReopenPOS
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class WooPosEntryActivity : ComponentActivity() {
    @Inject lateinit var shouldReopenPOS: WooPosShouldReopenPOS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = unwrap(this, intent)
        if (target == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            if (!WooPosActivity.admitEntry(this@WooPosEntryActivity, shouldReopenPOS)) return@launch
            finish()
            startActivity(target)
        }
    }

    companion object {
        private const val EXTRA_TARGET_CLASS = "woo_pos_entry_target_class"
        private const val EXTRA_TARGET_FLAGS = "woo_pos_entry_target_flags"

        fun wrap(context: Context, target: Intent): Intent = Intent(target).apply {
            setClass(context, WooPosEntryActivity::class.java)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_TARGET_CLASS, requireNotNull(target.component).className)
            putExtra(EXTRA_TARGET_FLAGS, target.flags)
        }

        internal fun unwrap(context: Context, entry: Intent): Intent? {
            val targetClass = entry.getStringExtra(EXTRA_TARGET_CLASS)
                ?.takeIf { it == MainActivity::class.java.name } ?: return null
            return Intent(entry).apply {
                setClassName(context, targetClass)
                flags = entry.getIntExtra(EXTRA_TARGET_FLAGS, 0)
                removeExtra(EXTRA_TARGET_CLASS)
                removeExtra(EXTRA_TARGET_FLAGS)
            }
        }
    }
}
