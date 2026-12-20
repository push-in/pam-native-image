import Foundation
import PamNative
import SDWebImage
import UIKit

public final class CachedImageFactory: NativeViewFactory, @unchecked Sendable {
    public init() {}
    public func create(context: AnyObject?, emit: @escaping (Data) -> Void) -> UIView { CachedImageView(emit: emit) }
    public func update(view: UIView, properties: [String: WireValue]) { (view as? CachedImageView)?.update(properties) }
    public func release(view: UIView) { (view as? CachedImageView)?.release() }
}

private final class CachedImageView: UIImageView, @unchecked Sendable {
    private let emit: (Data) -> Void
    private var source = ""
    private var placeholderSource = ""
    private let state = ImageLoadState<UIImage>()
    private var placeholderOperation: SDWebImageCombinedOperation?
    init(emit: @escaping (Data) -> Void) { self.emit = emit; super.init(frame: .zero); clipsToBounds = true }
    required init?(coder: NSCoder) { nil }
    func update(_ values: [String: WireValue]) {
        contentMode = switch values.integer("contentMode", 1) { case 2: .scaleAspectFill; case 3: .scaleToFill; case 4: .center; default: .scaleAspectFit }
        let next = values.text("source"), nextPlaceholder = values.text("placeholder")
        guard next != source || nextPlaceholder != placeholderSource else { return }
        source = next; placeholderSource = nextPlaceholder
        placeholderOperation?.cancel(); placeholderOperation = nil
        let load = state.begin()
        let crossfade = max(0, min(1_000, values.integer("crossfadeMillis", 120)))
        sd_imageTransition = crossfade == 0 ? nil : .fade(duration: Double(crossfade) / 1_000)
        if let url = resolve(next) {
            let policy = values.integer("cachePolicy", 1)
            let cacheType: SDImageCacheType = switch policy { case 2: .memory; case 3: .disk; case 4: .none; default: .all }
            var options: SDWebImageOptions = [.retryFailed, .scaleDownLargeImages]
            if policy == 4 { options.insert(.fromLoaderOnly) }
            let context: [SDWebImageContextOption: Any] = [.queryCacheType: cacheType.rawValue, .storeCacheType: cacheType.rawValue]
            // The placeholder below is shown once decoded, after this call has cleared the view.
            sd_setImage(with: url, placeholderImage: nil, options: options, context: context, progress: nil, completed: { [weak self] image, error, _, _ in
                guard let self else { return }
                if let image { self.state.sourceLoaded(load); self.send(["event": .integer(1), "width": .integer(Int64(image.size.width)), "height": .integer(Int64(image.size.height))]) }
                else { if let placeholder = self.state.sourceFailed(load) { self.image = placeholder }; self.send(["event": .integer(2), "message": .text(error?.localizedDescription ?? "Image load failed")]) }
            })
        } else {
            sd_cancelCurrentImageLoad(); image = nil
            send(["event": .integer(2), "message": .text("Invalid image source")])
        }
        // Decoded off the main thread by the same manager and caches; completion runs on the main queue.
        if !nextPlaceholder.isEmpty, let url = resolve(nextPlaceholder) {
            placeholderOperation = SDWebImageManager.shared.loadImage(with: url, options: [.scaleDownLargeImages], context: nil, progress: nil, completed: { [weak self] image, _, _, _, _, _ in
                guard let self, let image, let shown = self.state.placeholderLoaded(load, image) else { return }
                self.image = shown
            })
        }
    }
    func release() {
        placeholderOperation?.cancel(); placeholderOperation = nil
        sd_cancelCurrentImageLoad(); image = nil
        source = ""; placeholderSource = ""; _ = state.begin()
    }
    private func resolve(_ value: String) -> URL? { resolveImageSource(value, root: FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]) }
    private func send(_ values: [String: WireValue]) { if let data = try? WireMap.encode(values) { emit(data) } }
}
private extension Dictionary where Key == String, Value == WireValue { func text(_ key: String) -> String { if case let .text(value)? = self[key] { return value }; return "" }; func integer(_ key: String, _ fallback: Int64) -> Int64 { if case let .integer(value)? = self[key] { return value }; return fallback } }
