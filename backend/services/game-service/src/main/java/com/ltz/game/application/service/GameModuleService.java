package com.ltz.game.application.service;
import com.ltz.game.api.dto.response.GameModuleResponse;
import com.ltz.game.application.mapper.AchievementMapper;
import com.ltz.game.application.port.Actor;
import com.ltz.game.application.port.GameProvider;
import com.ltz.game.domain.entity.GameAchievementDefinition;
import com.ltz.game.domain.enums.ActorRole;
import com.ltz.game.domain.enums.AdminAuditAction;
import com.ltz.game.domain.enums.GameModuleType;
import com.ltz.game.domain.exception.AccessForbiddenException;
import com.ltz.game.domain.exception.GameConflictException;
import com.ltz.game.domain.exception.GameNotFoundException;
import com.ltz.game.domain.exception.InvalidGameRequestException;
import com.ltz.game.infrastructure.persistence.repository.GameAchievementRepository;
import com.ltz.game.infrastructure.persistence.repository.GameAchievementSyncRepository;
import com.ltz.game.infrastructure.persistence.repository.GameRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service @RequiredArgsConstructor
public class GameModuleService {
    private final GameRepository games;
    private final GameAchievementRepository achievements;
    private final AchievementMapper mapper;
    private final AdminAuditService audit;
    private final Clock clock;
    private final GameIdentityLocalGuard identityGuard;
    private final GameAchievementSyncRepository achievementSync;
    private final GameProvider provider;
    private final AchievementDemand achievementDemand;

    @Transactional(readOnly=true)
    public GameModuleResponse read(UUID gameId,GameModuleType type,int page,int size) {
        return readModule(gameId,type,page,size,1);
    }
    @Transactional(readOnly=true)
    public GameModuleResponse read(UUID gameId,GameModuleType type,int page,int size,int contractVersion) {
        return readModule(gameId,type,page,size,contractVersion);
    }
    private GameModuleResponse readModule(UUID gameId,GameModuleType type,int page,int size,int contractVersion) {
        if(contractVersion!=1 && contractVersion!=2) throw new InvalidGameRequestException("INVALID_MODULE_CONTRACT_VERSION");
        var paging=paging(page,size);
        games.findById(gameId).filter(com.ltz.game.domain.entity.Game::isActive).orElseThrow(GameNotFoundException::new);
        if(type!=GameModuleType.ACHIEVEMENTS && contractVersion==2) {
            String path="/api/v1/community/games/"+gameId+"/content?type="+type+"&page="+page+"&size="+size;
            return new GameModuleResponse(gameId,type,GameModuleResponse.State.EXTERNAL,List.of(),page,size,null,
                    new GameModuleResponse.ContentSource("COMMUNITY",path));
        }
        if(type!=GameModuleType.ACHIEVEMENTS)
            return new GameModuleResponse(gameId,type,GameModuleResponse.State.INTEGRATION_PENDING,List.of(),page,size,null);
        var result = response(gameId,achievements.findByGameIdAndVisibleTrue(gameId,paging),page,size);
        if (contractVersion == 1) return result;
        return new GameModuleResponse(gameId,type,result.state(),result.items(),page,size,result.totalElements(),null,syncState(gameId));
    }
    private GameModuleResponse.AchievementSync syncState(UUID gameId) {
        String externalId = achievementSync.steamAppId(gameId);
        if (externalId == null) return new GameModuleResponse.AchievementSync(GameModuleResponse.SyncState.UNSUPPORTED, null);
        achievementDemand.touch(gameId, true);
        return achievementSync.status(gameId).filter(status -> externalId.equals(status.externalId()))
                .map(this::describeStatus)
                .orElseGet(() -> describeSync("PENDING", null));
    }

    private GameModuleResponse.AchievementSync describeStatus(GameAchievementSyncRepository.Status status) {
        String outcome = status.leased() && status.lastSuccess() == null && clock.instant().isBefore(status.nextAttempt())
                ? "SYNCING" : status.outcome();
        return describeSync(outcome, status.lastSuccess());
    }

    private GameModuleResponse.AchievementSync describeSync(String outcome, Instant success) {
        var state = GameModuleResponse.SyncState.valueOf(outcome);
        boolean stale = success != null && (state == GameModuleResponse.SyncState.UNAVAILABLE
                || !clock.instant().isBefore(success.plus(state == GameModuleResponse.SyncState.EMPTY
                        ? GameAchievementSyncService.EMPTY_FRESHNESS : GameAchievementSyncService.FRESHNESS)));
        if (stale) state = GameModuleResponse.SyncState.STALE;
        if (state == GameModuleResponse.SyncState.PENDING && !provider.achievementsEnabled()) {
            state = GameModuleResponse.SyncState.UNAVAILABLE;
        }
        return new GameModuleResponse.AchievementSync(state, success);
    }

    @Transactional(readOnly=true)
    public GameModuleResponse management(Actor actor,UUID gameId,int page,int size) {
        requireAdmin(actor);
        games.findById(gameId).orElseThrow(GameNotFoundException::new);
        return response(gameId,achievements.findByGameIdAndProviderIsNull(gameId,paging(page,size)),page,size);
    }
    @Transactional
    public GameModuleResponse.Achievement put(Actor actor,UUID gameId,String code,AchievementEdit edit) {
        requireAdmin(actor);
        if(code==null || !RequestRules.TERM_CODE.matcher(code).matches()) throw new InvalidGameRequestException("INVALID_ACHIEVEMENT_CODE");
        String validTitle=RequestRules.text(edit.title(),120,"INVALID_ACHIEVEMENT");
        String validDescription=RequestRules.optionalText(edit.description(),2000,"INVALID_ACHIEVEMENT");
        String evidence=RequestRules.reason(edit.reason());
        identityGuard.requireWritable(gameId); // GAME-26
        games.lockGame(gameId).filter(com.ltz.game.domain.entity.Game::isActive).orElseThrow(GameNotFoundException::new);
        var value=achievements.findByGameIdAndCode(gameId,code).orElse(null);
        if(value==null) {
            if(edit.version()!=null) throw new GameConflictException("VERSION_CONFLICT");
            if(achievements.countByGameIdAndProviderIsNull(gameId)>=1000) throw new GameConflictException("ACHIEVEMENT_LIMIT_REACHED");
            value=new GameAchievementDefinition(); value.setGameId(gameId); value.setCode(code); value.setCreatedAt(clock.instant());
        } else if(edit.version()==null || edit.version()!=value.getVersion()) throw new GameConflictException("VERSION_CONFLICT");
        value.setTitle(validTitle); value.setDescription(validDescription); value.setVisible(edit.visible()); value.setUpdatedAt(clock.instant());
        value=achievements.saveAndFlush(value);
        audit.append(actor,ActorRole.ADMIN,AdminAuditAction.UPDATE_GAME,gameId,evidence,"achievement="+value.getId());
        return mapper.toResponse(value);
    }
    private GameModuleResponse response(UUID id,Page<GameAchievementDefinition> values,int page,int size) {
        return new GameModuleResponse(id,GameModuleType.ACHIEVEMENTS,
                values.getTotalElements()==0?GameModuleResponse.State.EMPTY:GameModuleResponse.State.AVAILABLE,
                values.stream().map(mapper::toResponse).toList(),page,size,values.getTotalElements());
    }
    static PageRequest paging(int page,int size) {
        if(page<0 || page>10000 || size<1 || size>50) throw new InvalidGameRequestException("INVALID_PAGINATION");
        return PageRequest.of(page,size,Sort.by("code").ascending().and(Sort.by("id")));
    }
    private void requireAdmin(Actor actor) {
        if(actor==null || !actor.has(ActorRole.ADMIN)) throw new AccessForbiddenException();
    }
}
