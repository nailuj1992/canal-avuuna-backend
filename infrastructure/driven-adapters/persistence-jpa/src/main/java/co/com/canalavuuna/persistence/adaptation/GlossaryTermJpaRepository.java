package co.com.canalavuuna.persistence.adaptation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface GlossaryTermJpaRepository extends JpaRepository<GlossaryTermEntity, UUID> {

    List<GlossaryTermEntity> findByTargetLocaleOrderBySourceTerm(String targetLocale);

    @Query("select count(t) > 0 from GlossaryTermEntity t where t.sourceLocale = :sourceLocale "
            + "and t.targetLocale = :targetLocale and lower(t.sourceTerm) = lower(:sourceTerm) and t.id <> :id")
    boolean existsOther(@Param("sourceLocale") String sourceLocale, @Param("targetLocale") String targetLocale,
                        @Param("sourceTerm") String sourceTerm, @Param("id") UUID id);
}
