import Foundation

/// HTTPS URLs pass through; any other value is a file inside `root`, or nil when it leaves it.
func resolveImageSource(_ value: String, root: URL) -> URL? {
    if value.hasPrefix("https://") { return URL(string: value) }
    if value.isEmpty { return nil }
    let base = root.standardizedFileURL.resolvingSymlinksInPath()
    let target = base.appendingPathComponent(value).standardizedFileURL.resolvingSymlinksInPath()
    return target.path.hasPrefix(base.path + "/") ? target : nil
}

/// Which image a view shows while a source and its placeholder load side by side.
///
/// The placeholder shows until the source loads, and stays when the source fails.
/// Results of a load that a newer `begin()` replaced are dropped. Every method returns
/// the image to show now, or nil to leave the view as it is.
final class ImageLoadState<Image: AnyObject> {
    private var generation = 0
    private var placeholder: Image?
    private var loaded = false

    func begin() -> Int {
        generation += 1
        placeholder = nil
        loaded = false
        return generation
    }

    func placeholderLoaded(_ load: Int, _ image: Image) -> Image? {
        guard load == generation else { return nil }
        placeholder = image
        return loaded ? nil : image
    }

    func sourceLoaded(_ load: Int) {
        if load == generation { loaded = true }
    }

    func sourceFailed(_ load: Int) -> Image? {
        load == generation && !loaded ? placeholder : nil
    }
}
