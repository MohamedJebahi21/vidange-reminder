import SwiftUI
import UIKit

extension Color {
    private static func rgb(_ hex: UInt32) -> UIColor {
        UIColor(red: CGFloat((hex >> 16) & 255) / 255,
                green: CGFloat((hex >> 8) & 255) / 255,
                blue: CGFloat(hex & 255) / 255, alpha: 1)
    }

    private static func adaptive(dark: UInt32, light: UInt32) -> Color {
        Color(uiColor: UIColor { traits in
            Color.rgb(traits.userInterfaceStyle == .dark ? dark : light)
        })
    }

    static let vrBackground = adaptive(dark: 0x111318, light: 0xF5F6F9)
    static let vrPanel = adaptive(dark: 0x1C2028, light: 0xFFFFFF)
    static let vrAccent = adaptive(dark: 0x8AB8FF, light: 0x005BC4)
    static let vrSuccess = adaptive(dark: 0x75D9AD, light: 0x08734D)
    static let vrOnAccent = adaptive(dark: 0x102340, light: 0xFFFFFF)
    static let vrHighlight = adaptive(dark: 0xB8A9FF, light: 0x6550B8)
    static let vrWarning = adaptive(dark: 0xFFC178, light: 0x925000)
    static let vrDanger = adaptive(dark: 0xFF929C, light: 0xB4233C)
    static let vrMuted = adaptive(dark: 0xB1BACB, light: 0x526075)
    static let vrHeroStart = adaptive(dark: 0x252A34, light: 0xEDF1F8)
    static let vrHeroEnd = vrPanel
    static let vrBorder = adaptive(dark: 0x363D49, light: 0xD5DBE5)
}
