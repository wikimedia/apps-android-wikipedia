package org.wikipedia.wikifun

import android.content.Context
import android.content.Intent
import android.os.Bundle
import org.wikipedia.activity.SingleFragmentActivity
import org.wikipedia.util.DeviceUtil

class WikiComicsActivity : SingleFragmentActivity<WikiComicsFragment>() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeviceUtil.setEdgeToEdge(this)
        disableFitsSystemWindows()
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
