import FittmmCore
import SwiftUI

@main
struct FittmmApp: App {
    @State private var model = AppModel()
    @AppStorage("theme") private var theme = "system"

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(model)
                .tint(Palette.primary)
                .preferredColorScheme(theme == "light" ? .light : theme == "dark" ? .dark : nil)
                .task { await model.load() }
        }
    }
}

struct RootView: View {
    @Environment(AppModel.self) private var model
    @AppStorage("welcomed") private var welcomed = false

    var body: some View {
        switch model.state {
        case .loading:
            ProgressView()
        case .unreadable(let message):
            UnreadableView(message: message)
        case .ready:
            if welcomed {
                MainTabs()
            } else {
                WelcomeView()
            }
        }
    }
}

struct MainTabs: View {
    var body: some View {
        TabView {
            HomeView()
                .tabItem { Label("Home", systemImage: "house") }
            NavigationStack { LibraryView() }
                .tabItem { Label("Exercises", systemImage: "dumbbell") }
            NavigationStack { VolumeView() }
                .tabItem { Label("Volume", systemImage: "chart.bar") }
            NavigationStack { SettingsView() }
                .tabItem { Label("Settings", systemImage: "gearshape") }
        }
    }
}

/// The saved file couldn't be read. Nothing is written over it unless the person asks.
struct UnreadableView: View {
    @Environment(AppModel.self) private var model
    let message: String
    @State private var confirming = false

    var body: some View {
        ContentUnavailableView {
            Label("Your data couldn't be read", systemImage: "exclamationmark.triangle")
        } description: {
            Text("It has been left as it is. \(message)")
        } actions: {
            Button("Try again") { Task { await model.load() } }
                .buttonStyle(.borderedProminent)
            Button("Erase it and start over", role: .destructive) { confirming = true }
        }
        .confirmationDialog("Erase your saved data? This can't be undone.", isPresented: $confirming,
                            titleVisibility: .visible) {
            Button("Erase", role: .destructive) { Task { await model.removeEverything() } }
        }
    }
}
