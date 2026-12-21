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

    static let vrDarkBg = Color(uiColor: rgb(0x0D1624))
    static let vrDarkPanel = Color(uiColor: rgb(0x172438))
    static let vrLightBg = Color(uiColor: rgb(0xF1F5FA))
    static let vrAccent = adaptive(dark: 0x63E3C5, light: 0x006D70)
    static let vrAccentDark = Color(uiColor: rgb(0x006D70))
    static let vrOnAccent = adaptive(dark: 0x09251F, light: 0xFFFFFF)
    static let vrHighlight = adaptive(dark: 0x86AEFF, light: 0x315EA8)
    static let vrWarning = adaptive(dark: 0xFFC178, light: 0x925000)
    static let vrDanger = adaptive(dark: 0xFF929C, light: 0xB4233C)
    static let vrMuted = adaptive(dark: 0xACBDD0, light: 0x50647A)
    static let vrHeroStart = adaptive(dark: 0x263D58, light: 0xDCECF5)
    static let vrHeroEnd = adaptive(dark: 0x172438, light: 0xFFFFFF)
    static let vrBorder = adaptive(dark: 0x35516E, light: 0xCBD9E5)
}
