package com.cohelper.family

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.cohelper.ui.LocalLaunchRequest
import com.cohelper.ui.LocalNavController
import com.cohelper.ui.longPressOpensDebug
import com.cohelper.ui.theme.ElderDimens

/**
 * Family mode, route "family": the join screen, then the family home. A placeholder until CH-26.
 * A `cohelper://join?code=` link arrives as `LocalLaunchRequest.current.joinLink`. Keep the long press on
 * the title: family phones never see the home screen, so it is their way into the debug screen.
 */
@Composable
fun FamilyRoute() {
    val nav = LocalNavController.current
    val launch = LocalLaunchRequest.current

    Column(
        modifier = Modifier.fillMaxSize().padding(ElderDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
    ) {
        Text(
            text = "Co-helper family",
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.longPressOpensDebug(nav),
        )
        Text(text = "Family mode placeholder (CH-26).", style = MaterialTheme.typography.bodyLarge)
        launch.joinLink?.let { Text(text = "Join link: $it", style = MaterialTheme.typography.bodyLarge) }
    }
}
