#version 330

uniform sampler2D InSampler;
uniform sampler2D HistorySampler;

layout(std140) uniform MotionConfig {
    float Amount;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 current = texture(InSampler, texCoord);
    vec4 history = texture(HistorySampler, texCoord);
    float amount = clamp(Amount, 0.0, 0.85) * clamp(history.a, 0.0, 1.0);
    fragColor = vec4(mix(current.rgb, history.rgb, amount), current.a);
}
