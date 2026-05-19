# TrailVision

TrailVision is a GPS navigation tool designed to provide real-time map displays, track visited areas, and record user movements. The application utilizes Geoapify for map rendering and OpenLibre for additional functionalities.

## Features

- **Real-time Map Display**: View your current location and navigate using an interactive map.
- **Route Tracking**: Automatically records your movements and highlights the routes taken.
- **Visited Areas**: Visualize areas you have visited with overlays on the map.
- **User Icon**: A user icon is displayed on the map to indicate your current position.

## Getting Started

### Prerequisites

- Android Studio Iguana or later
- Android SDK
- Geoapify API key (for map services)

### Installation

1. Clone the repository:
   ```
   git clone <repository-url>
   ```
2. Open the project in Android Studio.
3. Sync the project with Gradle files.
4. Add your Geoapify API key in the `MapFragment.java` file where the map is initialized.

### Running the Application

1. Connect your Android device or start an emulator.
2. Run the application from Android Studio.
3. Grant location permissions when prompted.

## Project Structure

- `app/src/main/java/ro/simona/trailvision/MainActivity.java`: Main entry point of the application.
- `app/src/main/java/ro/simona/trailvision/MapFragment.java`: Displays the real-time map and handles user interactions.
- `app/src/main/java/ro/simona/trailvision/LocationService.java`: Manages location updates and tracks user movements.
- `app/src/main/java/ro/simona/trailvision/RouteTracker.java`: Stores and manages recorded routes.
- `app/src/main/res/layout/activity_main.xml`: Layout for the main activity.
- `app/src/main/res/values/strings.xml`: String resources for the application.
- `app/src/main/res/values/colors.xml`: Color resources for UI elements.
- `app/src/main/res/drawable`: Contains drawable resources like user icons.
- `app/src/main/AndroidManifest.xml`: Application manifest with permissions and configurations.
- `app/androidTest/java/ro/simona/trailvision/ExampleInstrumentedTest.java`: Example instrumented test.
- `app/build.gradle`: Gradle build configuration for the app module.
- `build.gradle`: Top-level Gradle build configuration.
- `settings.gradle`: Gradle settings for module inclusion.
- `gradle.properties`: Properties for configuring the Gradle build system.

## Contributing

Contributions are welcome! Please open an issue or submit a pull request for any enhancements or bug fixes.

## License

This project is licensed under the MIT License. See the LICENSE file for details.