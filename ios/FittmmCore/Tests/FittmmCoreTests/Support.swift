import Foundation
import XCTest
@testable import FittmmCore

/// Files shared with the Android app, so both are tested against the same data.
enum Repo {
    static let root: URL = {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 {
            url.deleteLastPathComponent()
        }
        return url
    }()

    static let library: ExerciseLibrary = {
        let file = root.appendingPathComponent("android/app/src/main/assets/exercise_library.json")
        return try! ExerciseLibrary(data: Data(contentsOf: file))
    }()
}

func day(_ iso: String) -> Int {
    Day.number(iso)!
}

func session(_ localDate: String, _ exercises: [LoggedExercise], at seconds: Double = 0, id: Int = 1) -> Session {
    Session(id: id, loggedAt: Date(timeIntervalSince1970: seconds), localDate: localDate, day: "",
            exercises: exercises)
}

func lifted(_ name: String, _ sets: Int, _ reps: Int, _ pounds: Double) -> LoggedExercise {
    LoggedExercise(name: name, sets: Array(repeating: LoggedSet(reps: reps, weightLbs: pounds), count: sets))
}

func assertRefused(_ message: String, file: StaticString = #filePath, line: UInt = #line,
                   _ work: () throws -> Void) {
    XCTAssertThrowsError(try work(), file: file, line: line) { error in
        XCTAssertEqual((error as? RuleError)?.message, message, file: file, line: line)
    }
}
