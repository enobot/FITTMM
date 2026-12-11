import Foundation

/// Where the data lives: one JSON file in the app's private storage. Writes are atomic, and a file
/// that can't be read is left alone so nothing is ever overwritten by an empty one.
public actor DataStore {
    private let file: URL

    public init(file: URL) {
        self.file = file
    }

    public func load() throws -> AppData {
        if !FileManager.default.fileExists(atPath: file.path) {
            return AppData()
        }
        let data = try Data(contentsOf: file)
        let decoded = try JSONDecoder().decode(AppData.self, from: data)
        if decoded.version > AppData().version {
            throw RuleError("This data was saved by a newer version of FITTMM.")
        }
        return decoded
    }

    public func save(_ data: AppData) throws {
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(),
                                                withIntermediateDirectories: true)
        try JSONEncoder().encode(data).write(to: file, options: .atomic)
        // An atomic write makes a new file, so I mark it every time. Android keeps backups off too.
        var url = file
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try url.setResourceValues(values)
    }

    /// Removes the file itself, including one that can't be read.
    public func erase() throws {
        if FileManager.default.fileExists(atPath: file.path) {
            try FileManager.default.removeItem(at: file)
        }
    }
}
