package klite

import ch.tutteli.atrium.api.fluent.en_GB.toEqual
import ch.tutteli.atrium.api.verbs.expect
import org.junit.jupiter.api.Test

class BrowserTest {
  @Test fun `detects browser name and version`() {
    expect(detectBrowser("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/100.0.4896.88 Safari/537.36")).toEqual("Chrome/100.0.4896.88")
    expect(detectBrowser("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.4 Safari/605.1.15")).toEqual("Safari/15.4")
    expect(detectBrowser("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/100.0.4896.127 Safari/537.36 Edg/100.0.1185.50")).toEqual("Edg/100.0.1185.50")
    expect(detectBrowser("Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:99.0) Gecko/20100101 Firefox/99.0")).toEqual("Firefox/99.0")
    expect(detectBrowser("Mozilla/5.0+(compatible; UptimeRobot/2.0; http://www.uptimerobot.com/)")).toEqual("UptimeRobot/2.0")
    expect(detectBrowser("Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)")).toEqual("Googlebot/2.1")
    expect(detectBrowser("Mozilla/5.0 (iPhone; CPU iPhone OS 13_2_3 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/13.0.3 Mobile/15E148 Safari/604.1")).toEqual("Mobile/Safari/13.0.3")
    expect(detectBrowser("Mozilla/5.0 (iPhone; CPU iPhone OS 17_3_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148")).toEqual("Mobile/AppleWebKit/605.1.15")
    expect(detectBrowser("Mozilla/5.0 (iPhone; CPU iPhone OS 10_3 like Mac OS X) AppleWebKit/602.1.50 (KHTML, like Gecko) CriOS/56.0.2924.75 Mobile/14E5239e Safari/602.1")).toEqual("Mobile/CriOS/56.0.2924.75")
    expect(detectBrowser("Mozilla/5.0 (iPhone; CPU iPhone OS 14_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/14.0 EdgiOS/46.2.0 Mobile/15E148 Safari/605.1.15")).toEqual("Mobile/EdgiOS/46.2.0")
    expect(detectBrowser("Mozilla/5.0 (iPhone; CPU iPhone OS 14_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/123.0 Mobile/15E148 Safari/605.1.15")).toEqual("Mobile/FxiOS/123.0")
    expect(detectBrowser("Mozilla/5.0 (iPhone; CPU iPhone OS 17_3_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 [FBAN/FBIOS;FBAV/588.1.0.66.71;FBBV/1119078847;FBDV/iPhone14,2;FBMD/iPhone;FBSN/iOS;FBSV/27.2.1;FBSS/3;FBID/phone;FBLC/en_GB;FBOP/5;FBRV/1125220323;IABMV/1]")).toEqual("Mobile/FBIOS/AppleWebKit/605.1.15")
    expect(detectBrowser("Mozilla/5.0 (Linux; Android 13; SM-S901B Build/TP1A.220624.014; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/111.0.5563.116 Mobile Safari/537.36 [FB_IAB/FB4A;FBAV/408.0.0.33.109;FBBV/399654390;FBDM/{density=3.0,width=1080,height=2340};FBLC/en_US;FBSV/13;FBDV/SM-S901B;FBRV/0;]")).toEqual("Mobile/FBAN/Chrome/111.0.5563.116")
    expect(detectBrowser("Mozilla/5.0 (Linux; Android 12; Pixel 6) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/100.0.4896.127 Mobile Safari/537.36 [FBAN/FB4A;FBAV/376.0.0.30.110;FBBV/389654390;FBLC/en_GB;FBRV/0;]")).toEqual("Mobile/FBAN/Chrome/100.0.4896.127")
    expect(detectBrowser("Mozilla/5.0 (Linux; Android 6.0.1; Nexus 5X Build/MMB29P) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Mobile Safari/537.36 (compatible; Googlebot/2.1; +https://www.google.com/bot.html)")).toEqual("Googlebot/2.1/Mobile/Chrome/146")
    expect(detectBrowser("Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko; compatible; ClaudeBot/1.0; +claudebot@anthropic.com)")).toEqual("ClaudeBot/1.0/AppleWebKit/537.36")
  }
}
