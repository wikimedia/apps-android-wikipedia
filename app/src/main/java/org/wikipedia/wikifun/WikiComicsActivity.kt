package org.wikipedia.wikifun

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.addCallback
import org.wikipedia.Constants
import org.wikipedia.WikipediaApp
import org.wikipedia.activity.SingleFragmentActivity
import org.wikipedia.main.MainActivity
import org.wikipedia.navtab.NavTab
import org.wikipedia.util.DeviceUtil

class WikiComicsActivity : SingleFragmentActivity<WikiComicsFragment>() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeviceUtil.setEdgeToEdge(this)
        disableFitsSystemWindows()

        onBackPressedDispatcher.addCallback(this) {
            // Opened from a link (social or a fresh install) with nothing behind it: go to Home (Explore)
            if (!WikipediaApp.instance.haveMainActivity) {
                startActivity(MainActivity.newIntent(this@WikiComicsActivity)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(Constants.INTENT_RETURN_TO_MAIN, true)
                    .putExtra(Constants.INTENT_EXTRA_GO_TO_MAIN_TAB, NavTab.HOME.code()))
            }
            finish()
        }
    }

    override fun createFragment(): WikiComicsFragment {
        return WikiComicsFragment.newInstance()
    }

    companion object {
        fun newIntent(context: Context): Intent {
            return Intent(context, WikiComicsActivity::class.java)
        }
    }
}
