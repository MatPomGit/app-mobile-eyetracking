package com.edu.eyetracking

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.dp
import com.edu.eyetracking.measurement.SyntheticCalibrationCheck
import com.edu.eyetracking.ui.theme.EdgeEyeTrackingTheme
import android.app.Activity

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EdgeEyeTrackingTheme {
                EdgeEyeTrackingApp()
            }
        }
    }
}

@PreviewScreenSizes
@Composable
fun EdgeEyeTrackingApp() {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestinations.HOME) }
    val context = LocalContext.current

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            AppDestinations.entries.forEach {
                item(
                    icon = {
                        Icon(
                            painterResource(it.icon),
                            contentDescription = it.label
                        )
                    },
                    label = { Text(it.label) },
                    selected = it == currentDestination,
                    onClick = { currentDestination = it }
                )
            }
        }
    ) {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            when (currentDestination) {
                AppDestinations.HOME -> HomeScreen(
                    modifier = Modifier.padding(innerPadding),
                    onCloseApp = { (context as? Activity)?.finish() },
                    onNavigate = { currentDestination = it },
                    currentDestination = currentDestination
                )
                AppDestinations.MODULES -> ModulesScreen(
                    modifier = Modifier.padding(innerPadding)
                )
                AppDestinations.CALIBRATION -> CalibrationScreen(
                    modifier = Modifier.padding(innerPadding)
                )
                AppDestinations.TRACKING -> TrackingScreen(
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

enum class AppDestinations(
    val label: String,
    val icon: Int,
) {
    HOME("Start", R.drawable.ic_home),
    MODULES("Moduły", R.drawable.ic_favorite),
    CALIBRATION("Kalibracja", R.drawable.ic_account_box),
    TRACKING("Pomiary", R.drawable.ic_home),
}

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    onCloseApp: () -> Unit,
    onNavigate: (AppDestinations) -> Unit,
    currentDestination: AppDestinations
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Instrukcja aplikacji",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Witaj w Edge Eye Tracking. W zakładce Kalibracja możesz uruchomić test techniczny na danych syntetycznych. Pomiar wzroku wymaga jeszcze kamery i estymatora.",
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(8.dp))

        // Przyciski nawigacji z ramką dla aktualnie wybranego (jeśli dotyczy)
        AppDestinations.entries.filter { it != AppDestinations.HOME }.forEach { destination ->
            val isSelected = currentDestination == destination
            Button(
                onClick = { onNavigate(destination) },
                modifier = Modifier.fillMaxWidth(),
                border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                colors = if (isSelected) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(destination.label)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = { /* TODO: Opcje */ },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Opcje")
        }

        Button(
            onClick = onCloseApp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Zamknij aplikację")
        }
    }
}

@Composable
fun ModulesScreen(modifier: Modifier = Modifier) {
    val modules = listOf(
        "Akwizycja obrazu z przedniej kamery — do implementacji",
        "Estymator punktu patrzenia — do implementacji",
        "Kalibracja: dostępny test syntetyczny; tryb uczestnika w przygotowaniu",
        "Kontrola jakości i eksport badawczy — do implementacji"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Lista modułów śledzenia wzroku",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        LazyColumn {
            items(modules) { moduleName ->
                ListItem(
                    headlineContent = { Text(moduleName) },
                    trailingContent = {
                        Button(
                            onClick = {},
                            enabled = false,
                        ) {
                            Text("Planowany")
                        }
                    }
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun CalibrationScreen(modifier: Modifier = Modifier) {
    var result by rememberSaveable { mutableStateOf<Double?>(null) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Moduł Kalibracji",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Test dopasowuje przekształcenie na czterech wygenerowanych parach i oblicza błąd na trzech odrębnych parach.",
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 16.dp)
        )
        Text(
            text = "Test nie korzysta z kamery, nie zapisuje pomiaru i nie określa dokładności śledzenia wzroku.",
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = { result = SyntheticCalibrationCheck.heldOutRmse() },
        ) {
            Text("Uruchom test syntetyczny")
        }
        result?.let { rmse ->
            Text("RMSE w jednostkach znormalizowanych: %.3e".format(java.util.Locale.ROOT, rmse))
        }
    }
}

@Composable
fun TrackingScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Moduł Śledzenia",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Pipeline śledzenia wzroku nie jest jeszcze zaimplementowany. Ten ekran nie uruchamia kamery ani nie zapisuje danych gaze.",
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 16.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun HomeScreenPreview() {
    EdgeEyeTrackingTheme {
        HomeScreen(
            onCloseApp = {},
            onNavigate = {},
            currentDestination = AppDestinations.HOME
        )
    }
}