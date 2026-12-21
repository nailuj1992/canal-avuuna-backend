package co.com.canalavuuna.persistence.adaptation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(schema = "adaptation", name = "style_guide")
@Getter
@Setter
@NoArgsConstructor
public class StyleGuideEntity {

    @Id
    @Column(name = "target_locale", length = 10)
    private String targetLocale;

    @Column(name = "narrative_voice", length = 2000)
    private String narrativeVoice;

    @Column(name = "tone", length = 2000)
    private String tone;

    @Column(name = "formality", length = 2000)
    private String formality;

    @Column(name = "dialogue_style", length = 2000)
    private String dialogueStyle;

    @Column(name = "proper_nouns", length = 2000)
    private String properNouns;

    @Column(name = "terminology", length = 2000)
    private String terminology;

    @Column(name = "cultural_adaptation", length = 2000)
    private String culturalAdaptation;

    @Column(name = "emotional_intent", length = 2000)
    private String emotionalIntent;

    @Column(name = "additional_rules", length = 4000)
    private String additionalRules;

    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
