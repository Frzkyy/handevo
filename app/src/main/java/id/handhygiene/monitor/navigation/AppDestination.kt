package id.handhygiene.monitor.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.ui.graphics.vector.ImageVector
import id.handhygiene.monitor.R

enum class BottomDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector
) {
    DASHBOARD("dashboard", R.string.nav_dashboard, Icons.Rounded.Dashboard),
    MONITORING("monitoring", R.string.nav_monitoring, Icons.AutoMirrored.Rounded.FactCheck),
    PERSONNEL("personnel", R.string.nav_personnel, Icons.Rounded.Groups),
    HISTORY("history", R.string.nav_history, Icons.Rounded.History),
    REPORTS("reports", R.string.nav_reports, Icons.Rounded.Assessment)
}

object Routes {
    const val SETTINGS = "settings"
    const val EDIT_OBSERVATION = "monitoring/edit/{observationId}"

    fun editObservation(observationId: String): String = "monitoring/edit/$observationId"
}
