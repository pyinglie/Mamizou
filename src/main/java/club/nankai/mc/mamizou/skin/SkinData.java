package club.nankai.mc.mamizou.skin;

import java.util.Objects;

/**
 * Represents skin information and source.
 */
public final class SkinData {
    private final SourceType sourceType;
    private final String value; // path, url, or playerName
    private final ModelType modelType;
    public SkinData(SourceType sourceType, String value, ModelType modelType) {
        this.sourceType = Objects.requireNonNull(sourceType);
        this.value = Objects.requireNonNull(value);
        this.modelType = Objects.requireNonNullElse(modelType, ModelType.STEVE);
    }

    public SourceType getSourceType() {
        return sourceType;
    }

    public String getValue() {
        return value;
    }

    public ModelType getModelType() {
        return modelType;
    }

    @Override
    public String toString() {
        return "SkinData{" +
                "sourceType=" + sourceType +
                ", value='" + value + '\'' +
                ", modelType=" + modelType +
                '}';
    }

    public enum SourceType {
        LOCAL_FILE,
        URL,
        PLAYER_NAME
    }

    public enum ModelType {
        STEVE, // standard arms
        ALEX   // slim arms
    }
}

