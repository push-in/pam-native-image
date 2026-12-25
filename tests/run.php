<?php

declare(strict_types=1);

require dirname(__DIR__).'/vendor/autoload.php';

use Pam\Native\Image\ImageCachePolicy;
use Pam\Native\Image\ImageContentMode;
use Pam\Native\Image\NativeImage;
use Pam\Native\UI\CustomView;

$tests = 0;
$assert = static function (bool $condition, string $message) use (&$tests): void { $tests++; if (!$condition) { throw new RuntimeException($message); } };
$image = NativeImage::make('https://cdn.example.test/poster.webp')->contentMode(ImageContentMode::Cover)->cachePolicy(ImageCachePolicy::MemoryAndDisk)->crossfade();
$assert($image->toElement()::class === CustomView::class, 'Image must render as a native cached view.');
$assert($image !== $image->contentMode(ImageContentMode::Center), 'Builder must remain immutable.');
foreach (['', 'http://example.test/image.png', '../escape.png', '/absolute.png'] as $source) {
    try { NativeImage::make($source); throw new RuntimeException('Invalid source accepted.'); }
    catch (InvalidArgumentException) { $assert(true, 'Expected source rejection.'); }
}
$base = ['source' => 'https://cdn.example.test/poster.webp', 'contentMode' => 1, 'cachePolicy' => 1, 'crossfadeMillis' => 120];
$assert(
    NativeImage::make('https://cdn.example.test/poster.webp')->toElement() == CustomView::make('image.cached', $base),
    'Without placeholder() the view must not receive a placeholder property.',
);
foreach (['images/poster-blur.png', 'https://cdn.example.test/poster-blur.webp'] as $placeholder) {
    $assert(
        NativeImage::make('https://cdn.example.test/poster.webp')->placeholder($placeholder)->toElement() == CustomView::make('image.cached', $base + ['placeholder' => $placeholder]),
        "placeholder() must reach the native view as the placeholder property ({$placeholder}).",
    );
}
foreach (['', 'http://example.test/blur.png', '../blur.png', '/blur.png', 'images/./blur.png'] as $placeholder) {
    try { NativeImage::make('https://cdn.example.test/poster.webp')->placeholder($placeholder); throw new RuntimeException('Invalid placeholder accepted.'); }
    catch (InvalidArgumentException) { $assert(true, 'Expected placeholder rejection.'); }
}
echo "PASS cached native image contract\n{$tests} assertions, 0 failures\n";
