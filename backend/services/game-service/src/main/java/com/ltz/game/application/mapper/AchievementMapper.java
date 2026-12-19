package com.ltz.game.application.mapper;
import com.ltz.game.api.dto.response.GameModuleResponse.Achievement;
import com.ltz.game.domain.entity.GameAchievementDefinition;
import org.springframework.stereotype.Component;
@Component
public class AchievementMapper {
    public Achievement toResponse(GameAchievementDefinition value) {
        return new Achievement(value.getId(),value.getCode(),value.getTitle(),value.isHidden() ? null : value.getDescription(),
                value.isVisible(),value.getVersion(),value.getProvider() == null ? "ADMIN" : value.getProvider(),
                value.getUpdatedAt(), value.getExternalId(), value.getIconUrl(), value.getLockedIconUrl(), value.isHidden(), value.getGlobalPercent(),
                value.getTitleTr(), value.isHidden() ? null : value.getDescriptionTr());
    }
}
