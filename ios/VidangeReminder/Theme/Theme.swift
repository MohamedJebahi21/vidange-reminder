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

    static let vrDarkBg = Color(uiColor: rgb(0x101C20))
    static let vrDarkPanel = Color(uiColor: rgb(0x192A30))
    static let vrLightBg = Color(uiColor: rgb(0xF2F5F2))
    static let vrAccent = adaptive(dark: 0x73D8BC, light: 0x006B58)
    static let vrAccentDark = Color(uiColor: rgb(0x006B58))
    static let vrOnAccent = adaptive(dark: 0x102A24, light: 0xFFFFFF)
    static let vrHighlight = adaptive(dark: 0x91B9E8, light: 0x315EA8)
    static let vrWarning = adaptive(dark: 0xFFC178, light: 0x925000)
    static let vrDanger = adaptive(dark: 0xFF929C, light: 0xB4233C)
    static let vrMuted = adaptive(dark: 0xAEC1C4, light: 0x50647A)
    static let vrHeroStart = adaptive(dark: 0x22363C, light: 0xE4EFEB)
    static let vrHeroEnd = adaptive(dark: 0x192A30, light: 0xFFFFFF)
    static let vrBorder = adaptive(dark: 0x344B53, light: 0xCADAD5)
}
