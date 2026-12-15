# SafeWalk (Android)

SafeWalk is an Android safety and navigation app designed to help users walk confidently, search destinations, view routes on a map, and trigger emergency alerts or share location when needed.

## Features
- **Interactive Map & Route Navigation:** View current location, search destinations, and preview walking routes.
- **Emergency SOS & Location Sharing:** Quick emergency alert flow and location/SMS support for trusted contacts.
- **Background & Permission Handling:** Runtime permissions for location, network access, and SMS/emergency actions.

## Tech Stack
- **Language:** Kotlin (Android Studio)
- **UI:** XML Layouts / Material Components (or Jetpack Compose)
- **Mapping & Location:** Map / Location SDK (e.g., OSMDroid / Mapbox / Google Maps & Fused Location)

## Project Structure
```text
SafeWalk-Android-App/
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/ or kotlin/   # Activities, services, map & SOS logic
│   │   │   ├── res/               # Layouts, drawables, strings, themes
│   │   │   └── AndroidManifest.xml
│   └── build.gradle(.kts)
├── gradle/
└── README.md
