package co.com.canalavuuna.persistence.adaptation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface StyleGuideJpaRepository extends JpaRepository<StyleGuideEntity, String> {

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update StyleGuideEntity g set g.narrativeVoice = :#{#e.narrativeVoice}, g.tone = :#{#e.tone}, "
            + "g.formality = :#{#e.formality}, g.dialogueStyle = :#{#e.dialogueStyle}, "
            + "g.properNouns = :#{#e.properNouns}, g.terminology = :#{#e.terminology}, "
            + "g.culturalAdaptation = :#{#e.culturalAdaptation}, g.emotionalIntent = :#{#e.emotionalIntent}, "
            + "g.additionalRules = :#{#e.additionalRules}, g.version = :#{#e.version}, g.updatedAt = :#{#e.updatedAt} "
            + "where g.targetLocale = :#{#e.targetLocale} and g.version = :expected")
    int updateIfVersion(@Param("e") StyleGuideEntity e, @Param("expected") int expected);

    @Modifying
    @Query(value = "INSERT INTO adaptation.style_guide (target_locale, version, updated_at) VALUES (:locale, 0, :at) "
            + "ON CONFLICT (target_locale) DO NOTHING", nativeQuery = true)
    int insertEmpty(@Param("locale") String locale, @Param("at") Instant at);
}
