import FittmmCore
import Foundation
import Observation

/// Holds what the screens show and is the only thing that writes it to disk.
@MainActor
@Observable
final class AppModel {
    enum State: Equatable {
        case loading
        case ready
        case unreadable(String)
    }

    private(set) var state = State.loading
    private(set) var data = AppData()

    let library: ExerciseLibrary
    @ObservationIgnored private let store: DataStore
    /// The last change asked for. Each one waits for the one before, so none is lost.
    @ObservationIgnored private var pending: Task<String?, Never>?

    init() {
        // The library ships inside the app, so failing to read it is a broken build
        let url = Bundle.main.url(forResource: "exercise_library", withExtension: "json")!
        library = try! ExerciseLibrary(data: Data(contentsOf: url))
        let folder = URL.applicationSupportDirectory.appending(path: "FITTMM")
        store = DataStore(file: folder.appending(path: "data.json"))
    }

    var today: Int {
        Day.today()
    }

    var metric: Bool {
        data.profile.unitSystem == .metric
    }

    func load() async {
        #if DEBUG
        // UI tests start from an empty phone
        if state == .loading && ProcessInfo.processInfo.arguments.contains("-reset") {
            try? await store.erase()
            for key in ["welcomed", "theme"] {
                UserDefaults.standard.removeObject(forKey: key)
            }
        }
        #endif
        do {
            data = try await store.load()
            state = .ready
        } catch {
            state = .unreadable(error.localizedDescription)
        }
    }

    /// Applies a change and saves it. Returns the message to show if it was refused or not saved,
    /// in which case nothing changed.
    func change(_ edit: @escaping (inout AppData) throws -> Void) async -> String? {
        let previous = pending
        let task = Task { () -> String? in
            _ = await previous?.value
            guard state == .ready else {
                return "Not saved. Your data isn't loaded."
            }
            var next = data
            do {
                try edit(&next)
            } catch {
                return error.localizedDescription
            }
            do {
                try await store.save(next)
            } catch {
                return "Not saved. \(error.localizedDescription)"
            }
            data = next
            return nil
        }
        pending = task
        return await task.value
    }

    func removeEverything() async {
        _ = await pending?.value
        do {
            try await store.erase()
        } catch {
            state = .unreadable(error.localizedDescription)
            return
        }
        data = AppData()
        state = .ready
        // Written rather than removed, so the screens that watch these notice
        UserDefaults.standard.set(false, forKey: "welcomed")
        UserDefaults.standard.set("system", forKey: "theme")
    }
}
