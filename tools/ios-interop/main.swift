// Checks that data written by one app is read by the other, using the iOS app's own code.
//
// run.sh compiles this file together with `Sources/KitbagCore` and `App/Backup/BackupManager.swift` from a checkout of
// the iOS app, so nothing here reimplements an iOS format. All data is invented.
//
//   interop make <folder>                   write the fixtures the Android tests read
//   interop check <android> <ios>           restore both backups with the iOS code and compare what it reads
//   interop read <android>                  restore one backup with the iOS code and report what it reads
//   interop term <file> / deadlines <file>  read a JSON file exported by Android

import Foundation

struct CheckFailed: Error, CustomStringConvertible {
  var description: String
  init(_ description: String) { self.description = description }
}

func expect(_ condition: Bool, _ message: @autoclosure () -> String) throws {
  if !condition { throw CheckFailed(message()) }
}

func uuid(_ n: Int) -> UUID { UUID(uuidString: String(format: "00000000-0000-4000-8000-%012d", n))! }

func instant(_ text: String) -> Date { ISO8601DateFormatter().date(from: text)! }

let chicago: Calendar = {
  var calendar = Calendar(identifier: .gregorian)
  calendar.timeZone = TimeZone(identifier: "America/Chicago")!
  return calendar
}()

let fixedNow = instant("2026-10-01T15:00:00Z")

// MARK: Invented data

func sampleLibrary() -> TimetableLibrary {
  let lecture = Meeting(
    id: uuid(11), kind: "LEC", section: "001", days: [.monday, .wednesday], start: TimeOfDay(hour: 9, minute: 55),
    end: TimeOfDay(hour: 10, minute: 45), location: "Room 100, Example Hall", instructor: "R. Sample")
  let lab = Meeting(
    id: uuid(12), kind: "LAB", section: "301", days: [.friday], start: TimeOfDay(hour: 13, minute: 20),
    end: TimeOfDay(hour: 15, minute: 15), location: "Lab 2")
  let saturday = Meeting(
    id: uuid(13), kind: "", section: "", days: [.saturday], start: TimeOfDay(hour: 10, minute: 0),
    end: TimeOfDay(hour: 11, minute: 0))
  let fall = Timetable(
    id: uuid(1), title: "2026 Fall Semester Timetable (Example University)", year: 2026, season: .fall,
    startDate: LocalDate(year: 2026, month: 9, day: 2), endDate: LocalDate(year: 2026, month: 12, day: 11),
    courses: [
      Course(
        id: uuid(21), code: "A B 101", title: "Introduction to Examples", color: .mint, meetings: [lecture, lab],
        credits: 3, grade: "AB"),
      Course(
        id: uuid(22), code: "C D 210", title: "例の解析", color: .rose, meetings: [saturday], credits: 4,
        gpaMode: .excluded),
    ])
  let spring = Timetable(
    id: uuid(2), title: "2025 Spring", year: 2025, season: .spring,
    courses: [
      Course(id: uuid(23), code: "E F 1", title: "Earlier course", color: .sky, credits: 2.5, grade: "Good"),
      Course(id: uuid(24), code: "E F 2", color: .sage, credits: 1, grade: "Pass", gpaMode: .passFail),
    ],
    gradeScaleID: "custom-1", countsInCumulativeGPA: false, gradesOnly: true)
  return TimetableLibrary(timetables: [fall, spring], preferredID: uuid(1))
}

func sampleDeadlines() -> DeadlineBook {
  DeadlineBook(deadlines: [
    Deadline(
      id: uuid(31), title: "Problem set 3", kind: .assignment, courseID: uuid(21),
      date: LocalDate(year: 2026, month: 10, day: 5), time: TimeOfDay(hour: 23, minute: 59),
      note: "Chapters 1; 2, 3\nSubmit as one file \\ PDF",
      alerts: [
        DeadlineAlert(id: uuid(41), amount: 1, unit: .days), DeadlineAlert(id: uuid(42), amount: 3, unit: .hours),
      ]),
    Deadline(
      id: uuid(32), title: "Midterm exam", kind: .exam, courseID: uuid(22),
      date: LocalDate(year: 2026, month: 10, day: 22),
      alerts: [DeadlineAlert(id: uuid(43), amount: 1, unit: .weeks, timeOfDay: TimeOfDay(hour: 8, minute: 0))],
      sourceUID: "midterm-1@example.invalid"),
    Deadline(
      id: uuid(33), title: "Reading quiz", kind: .quiz, date: LocalDate(year: 2026, month: 9, day: 30),
      time: TimeOfDay(hour: 9, minute: 0), isDone: true, alerts: []),
    Deadline(
      id: uuid(34),
      title: "研究発表の資料をまとめて共有フォルダに提出する（図と表を含め，参考文献の一覧も付ける）🙂",
      kind: .project, date: LocalDate(year: 2026, month: 11, day: 12),
      alerts: [DeadlineAlert(id: uuid(44), amount: 1, unit: .days)]),
  ])
}

func sampleNotes() -> NoteBook {
  let photo = uuid(61)
  let document = uuid(62)
  return NoteBook(notes: [
    Note(
      id: uuid(51), body: "# 見出し\n- [ ] item\n本文 **bold** and `code`", isPinned: true,
      createdAt: instant("2026-09-10T12:00:00Z"), modifiedAt: instant("2026-09-11T08:30:15Z"), courseID: uuid(21),
      attachments: [
        NoteAttachment(
          id: photo, name: "photo.png", storedName: NoteAttachment.storedName(id: photo, originalName: "photo.png"),
          byteCount: samplePNG.count, addedAt: instant("2026-09-10T12:01:00Z")),
        NoteAttachment(
          id: document, name: "資料 1.txt",
          storedName: NoteAttachment.storedName(id: document, originalName: "資料 1.txt"),
          byteCount: sampleText.count, addedAt: instant("2026-09-10T12:02:00Z")),
      ]),
    Note(id: uuid(52), body: "Second note", createdAt: instant("2026-09-12T00:00:00Z")),
  ])
}

let samplePNG = Data(
  base64Encoded:
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==")!
let sampleText = Data("添付のテキスト\n".utf8)

func sampleScales() -> [GradeScale] {
  [
    GradeScale(
      id: "custom-1", name: "Exchange term",
      grades: [
        .init(label: "Excellent", points: 4), .init(label: "Good", points: 3), .init(label: "Fail", points: 0),
        .init(label: "Pass", points: nil, earnsCredit: true),
      ])
  ]
}

func samplePreferences() -> NotificationPreferences {
  var preferences = NotificationPreferences()
  preferences.deadlineKinds = [.assignment, .exam, .quiz]
  preferences.allDayTime = TimeOfDay(hour: 8, minute: 30)
  preferences.setAlerts([DeadlineAlert(id: uuid(45), amount: 2, unit: .days)], for: .assignment)
  preferences.followUpDays = 2
  preferences.classesEnabled = true
  preferences.classLeadMinutes = 15
  preferences.mutedCourseIDs = [uuid(22)]
  preferences.signatureEnabled = false
  preferences.quietHoursEnabled = true
  preferences.quietStart = TimeOfDay(hour: 23, minute: 0)
  preferences.quietEnd = TimeOfDay(hour: 6, minute: 30)
  return preferences
}

func sampleDataUse() -> DataUseSettings {
  var settings = DataUseSettings()
  settings.saveMobileData = false
  settings.weatherOnWiFi = .every15Minutes
  settings.weatherOnMobile = .notOnMobile
  settings.calendarsOnWiFi = .every6Hours
  settings.calendarsOnMobile = .manual
  settings.monthlyMobileLimit = 25_000_000
  return settings
}

/// The settings as the iOS stores write them: text for single choices, JSON bytes for the rest.
func sampleSettings() throws -> [String: Any] {
  let encoder = JSONEncoder()
  encoder.outputFormatting = [.sortedKeys]
  return [
    "kitbag.theme": "slate", "kitbag.appearance": "dark", "kitbag.style": "bento",
    "kitbag.layout.tools": try encoder.encode(HomeLayout(order: ["notes", "calendar"], hidden: ["gpa"])),
    "kitbag.layout.sections": try encoder.encode(HomeLayout(order: [], hidden: ["weather"])),
    "kitbag.notificationPreferences": try encoder.encode(samplePreferences()),
    "kitbag.customGradeScales": try encoder.encode(sampleScales()),
    "kitbag.gradeScale": "custom-1",
    "kitbag.dataUse.settings": try encoder.encode(sampleDataUse()),
    "weather.place": try encoder.encode(
      Place(name: "Sendai", detail: "Miyagi, Japan", latitude: 38.27, longitude: 140.87)),
    "weather.units": "metric", "kitbag.language": "ja",
  ]
}

// MARK: Reading with the iOS code

struct Everything: Equatable {
  var library: TimetableLibrary
  var deadlines: DeadlineBook
  var notes: NoteBook
  var attachments: [String: Data]
  var toolsLayout: HomeLayout?
  var sectionsLayout: HomeLayout?
  var preferences: NotificationPreferences?
  var scales: [GradeScale]?
  var dataUse: DataUseSettings?
  var place: Place?
  var texts: [String: String]
}

let choices: [String: [String]] = [
  "kitbag.theme": ["ivory", "slate", "midnight", "forest", "system"],
  "kitbag.appearance": ["system", "light", "dark"],
  "kitbag.style": ["classic", "glass", "bento", "editorial", "compact"],
  "weather.units": ["automatic", "metric", "us"],
  "kitbag.language": LanguageChoice.allCases.map(\.rawValue),
]

func clearSettings() {
  let defaults = memoryDefaults
  for key in defaults.dictionaryRepresentation().keys where key.hasPrefix("kitbag.") || key.hasPrefix("weather.") {
    defaults.removeObject(forKey: key)
  }
}

func decodeSetting<Value: Decodable>(_ key: String, as type: Value.Type) throws -> Value? {
  guard let object = memoryDefaults.object(forKey: key) else { return nil }
  guard let data = object as? Data else { throw CheckFailed("\(key) is not stored as data") }
  do {
    return try JSONDecoder().decode(Value.self, from: data)
  } catch {
    throw CheckFailed("the iOS app cannot read \(key): \(error)")
  }
}

/// Restores a backup with the iOS app's own code into an empty folder, then loads everything as its stores do.
func restore(_ backup: URL, into root: URL) throws -> Everything {
  try? FileManager.default.removeItem(at: root)
  try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
  interopRoot = root
  clearSettings()
  do {
    try BackupManager().restore(from: backup, now: fixedNow)
  } catch {
    throw CheckFailed("the iOS app cannot restore \(backup.lastPathComponent): \(error)")
  }

  func load<Value>(_ name: String, _ read: (Data) throws -> Value, _ empty: Value) throws -> Value {
    guard let data = try? Data(contentsOf: AppFiles.url(name)) else { return empty }
    do { return try read(data) } catch { throw CheckFailed("the iOS app cannot read \(name): \(error)") }
  }
  let notes = try load("notes.json", NoteBook.init(fileData:), NoteBook())
  var attachments: [String: Data] = [:]
  for note in notes.notes {
    for attachment in note.attachments {
      // NoteStore looks for an attachment here; on a phone this path is case-sensitive.
      let path = "Attachments/\(note.id.uuidString)/\(attachment.storedName)"
      let folder = AppFiles.url("Attachments")
      let names = (try? FileManager.default.subpathsOfDirectory(atPath: folder.path)) ?? []
      try expect(
        names.contains(String(path.dropFirst("Attachments/".count))), "missing attachment at \(path): \(names)")
      let data = try Data(contentsOf: AppFiles.url(path))
      try expect(data.count == attachment.byteCount, "wrong size for \(path)")
      attachments[path] = data
    }
  }
  var texts: [String: String] = [:]
  for key in choices.keys.sorted() + ["kitbag.gradeScale"] {
    guard let object = memoryDefaults.object(forKey: key) else { continue }
    guard let text = object as? String else { throw CheckFailed("\(key) is not stored as text") }
    if let allowed = choices[key] { try expect(allowed.contains(text), "\(key) has the unknown value \(text)") }
    texts[key] = text
  }
  return Everything(
    library: try load("timetables.json", TimetableLibrary.init(fileData:), TimetableLibrary()),
    deadlines: try load("deadlines.json", DeadlineBook.init(fileData:), DeadlineBook()),
    notes: notes, attachments: attachments,
    toolsLayout: try decodeSetting("kitbag.layout.tools", as: HomeLayout.self),
    sectionsLayout: try decodeSetting("kitbag.layout.sections", as: HomeLayout.self),
    preferences: try decodeSetting("kitbag.notificationPreferences", as: NotificationPreferences.self),
    scales: try decodeSetting("kitbag.customGradeScales", as: [GradeScale].self),
    dataUse: try decodeSetting("kitbag.dataUse.settings", as: DataUseSettings.self),
    place: try decodeSetting("weather.place", as: Place.self), texts: texts)
}

// MARK: Commands

func make(_ folder: URL, work: URL) throws {
  try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
  interopRoot = work.appending(path: "make")
  try? FileManager.default.removeItem(at: interopRoot)
  clearSettings()

  let library = sampleLibrary()
  let deadlines = sampleDeadlines()
  let notes = sampleNotes()
  try FileManager.default.createDirectory(at: interopRoot, withIntermediateDirectories: true)
  try library.fileData().write(to: AppFiles.url("timetables.json"))
  try deadlines.fileData().write(to: AppFiles.url("deadlines.json"))
  try notes.fileData().write(to: AppFiles.url("notes.json"))
  for note in notes.notes {
    for attachment in note.attachments {
      let target = AppFiles.url("Attachments/\(note.id.uuidString)/\(attachment.storedName)")
      try FileManager.default.createDirectory(at: target.deletingLastPathComponent(), withIntermediateDirectories: true)
      try (attachment.isImage ? samplePNG : sampleText).write(to: target)
    }
  }
  for (key, value) in try sampleSettings() { memoryDefaults.set(value, forKey: key) }

  let staging = work.appending(path: "staging")
  try FileManager.default.createDirectory(at: staging, withIntermediateDirectories: true)
  try BackupManager().write(to: folder.appending(path: "backup.kitbag"), staging: staging, now: fixedNow)

  let term = library.timetables[0]
  let code = { (id: UUID) in term.course(id: id)?.code }
  try term.fileData().write(to: folder.appending(path: "term.json"))
  try deadlines.fileData().write(to: folder.appending(path: "deadlines.json"))
  try Data(
    ICSWriter.deadlines(
      deadlines.deadlines, courseCode: code, calendar: chicago, now: fixedNow,
      allDayTime: samplePreferences().allDayTime
    ).utf8
  ).write(to: folder.appending(path: "deadlines.ics"))
  try Data(ICSWriter.classes(of: term, calendar: chicago, now: fixedNow).utf8)
    .write(to: folder.appending(path: "classes.ics"))
}

func run() throws {
  let arguments = Array(CommandLine.arguments.dropFirst())
  let work = URL(fileURLWithPath: ProcessInfo.processInfo.environment["INTEROP_WORK"] ?? "build/ios-interop")
  defer { clearSettings() }
  switch arguments.first {
  case "make" where arguments.count == 2:
    try make(URL(fileURLWithPath: arguments[1]), work: work)
    print("wrote the fixtures to \(arguments[1])")
  case "check" where arguments.count == 3:
    let android = try restore(URL(fileURLWithPath: arguments[1]), into: work.appending(path: "android"))
    let ios = try restore(URL(fileURLWithPath: arguments[2]), into: work.appending(path: "ios"))
    try expect(android.library == ios.library, "timetables differ")
    try expect(android.deadlines == ios.deadlines, "deadlines differ")
    try expect(android.notes == ios.notes, "notes differ")
    try expect(android.attachments == ios.attachments, "attachments differ")
    try expect(android.toolsLayout == ios.toolsLayout, "tool order differs")
    try expect(android.sectionsLayout == ios.sectionsLayout, "Today order differs")
    try expect(android.preferences == ios.preferences, "reminder choices differ")
    try expect(android.scales == ios.scales, "grading systems differ")
    try expect(android.dataUse == ios.dataUse, "data use choices differ")
    try expect(android.place == ios.place, "weather place differs")
    try expect(android.texts == ios.texts, "settings differ: \(android.texts) and \(ios.texts)")
    print("iOS reads the Android backup and finds the same data as in its own")
  case "read" where arguments.count == 2:
    let everything = try restore(URL(fileURLWithPath: arguments[1]), into: work.appending(path: "read"))
    print(
      "iOS reads it: \(everything.library.timetables.count) terms, \(everything.deadlines.deadlines.count) deadlines, "
        + "\(everything.notes.notes.count) notes, \(everything.attachments.count) attachments, "
        + "settings \(everything.texts.keys.sorted())")
  case "term" where arguments.count == 2:
    let term = try Timetable(fileData: Data(contentsOf: URL(fileURLWithPath: arguments[1])))
    print("iOS reads the term: \(term.courses.count) courses")
  case "deadlines" where arguments.count == 2:
    let book = try DeadlineBook(fileData: Data(contentsOf: URL(fileURLWithPath: arguments[1])))
    print("iOS reads \(book.deadlines.count) deadlines")
  default:
    throw CheckFailed("usage: interop make <folder> | check <android> <ios> | read <file> | term <file> | deadlines <file>")
  }
}

do {
  try run()
} catch {
  FileHandle.standardError.write(Data("FAILED: \(error)\n".utf8))
  exit(1)
}
