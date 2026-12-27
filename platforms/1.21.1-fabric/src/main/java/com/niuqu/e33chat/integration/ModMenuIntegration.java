package com.niuqu.e33chat.integration;

import com.niuqu.e33chat.config.ChatBubbleConfigScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

public class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return ChatBubbleConfigScreen::new;
    }
}
