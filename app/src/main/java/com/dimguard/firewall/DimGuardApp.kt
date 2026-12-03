package com.dimguard.firewall

import android.app.Application
import com.dimguard.firewall.data.FirewallRepository

class DimGuardApp : Application() {
    val repository: FirewallRepository by lazy {
        FirewallRepository(applicationContext)
    }
}
