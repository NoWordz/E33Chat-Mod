"""Source contracts for the four clients. No Gradle required."""
import json
from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[1]
PACKAGE = Path('src/main/java/com/niuqu/e33chat')
TARGETS = {
    '1.20.1-forge': 'mixins.e33chat.json',
    '1.21.1-neoforge': 'e33chat.mixins.json',
    '1.21.11-fabric': 'e33chat.client.mixins.json',
    '1.21.1-fabric': 'e33chat.client.mixins.json',
}


class ChatEntryHudTest(unittest.TestCase):
    def test_vanilla_entry_and_sleep(self):
        for target, config in TARGETS.items():
            with self.subTest(target=target):
                platform = ROOT / 'platforms' / target
                fabric = target.endswith('fabric')
                registrations = json.loads((platform / 'src/main/resources' / config).read_text('utf8'))
                self.assertEqual(registrations['client'].count('MinecraftClientMixin'), 1)
                base = platform if fabric else ROOT / 'layers/mapping/official'
                mixin = (base / PACKAGE / 'mixin/MinecraftClientMixin.java').read_text('utf8')
                listener = mixin if fabric else (platform / PACKAGE / 'ChatBubbleClientListener.java').read_text('utf8')
                self.assertIn('SleepingChatScreen' if fabric else 'InBedChatScreen', listener)
                self.assertIn('new BedScreen()', listener)
                self.assertNotIn('instanceof ChatScreen', listener + mixin)
                self.assertNotIn('getChatInitialText', listener + mixin)
                self.assertIn('@Inject(method = "openChatScreen", at = @At("HEAD"), cancellable = true)', mixin)
                entry = mixin.split('method = "openChatScreen"')[1].split('\n    }')[0]
                self.assertIn('!cfg.enabled()' if fabric else '!ChatBubbleConfig.ENABLED.get()', entry)
                self.assertLess(entry.index('new ChatBubbleScreen(text)'), entry.index('ci.cancel()'))

    def test_hud_uses_gui_coordinates(self):
        for target in TARGETS:
            with self.subTest(target=target):
                platform = ROOT / 'platforms' / target
                path = PACKAGE / 'render/ChatBubbleHudOverlay.java'
                if not (platform / path).is_file():
                    parent = json.loads((ROOT / 'versions/targets.json').read_text('utf8'))[target]['inherits']
                    platform = ROOT / 'platforms' / parent
                hud = (platform / path).read_text('utf8')
                size, scale = ('Scaled', 'ScaleFactor') if target.endswith('fabric') else ('GuiScaled', 'GuiScale')
                self.assertIn(f'new UiViewport(w.get{size}Width(), w.get{size}Height(), w.get{scale}(), 1f)', hud)
                self.assertNotIn('UiViewport.fit(', hud)
                self.assertIn('viewport.height()', hud.split('boolean isMouseOverIcon')[1])


if __name__ == '__main__':
    unittest.main()
