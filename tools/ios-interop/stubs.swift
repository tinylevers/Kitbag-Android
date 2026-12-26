import Foundation

nonisolated(unsafe) var interopRoot = URL(fileURLWithPath: "/dev/null")
enum AppFiles { static func url(_ name: String) -> URL { interopRoot.appending(path: name) } }
enum BackupFolderStore {
  static let bookmarkKey = "kitbag.backupFolderBookmark"
  static let lastBackupKey = "kitbag.backupFolderLast"
  static let nameKey = "kitbag.backupFolderName"
}
enum DataUseStore { static let usageKey = "kitbag.dataUse.usage" }
enum LegacyGuestCleanup { static let doneKey = "kitbag.legacyGuestCleanup.v1" }

/// The settings, kept in memory: the tool must not write to the preferences of the Mac it runs on.
final class MemoryDefaults: UserDefaults {
  private var values: [String: Any] = [:]
  override func object(forKey key: String) -> Any? { values[key] }
  override func set(_ value: Any?, forKey key: String) { values[key] = value }
  override func removeObject(forKey key: String) { values[key] = nil }
  override func dictionaryRepresentation() -> [String: Any] { values }
}
nonisolated(unsafe) let memoryDefaults = MemoryDefaults()
