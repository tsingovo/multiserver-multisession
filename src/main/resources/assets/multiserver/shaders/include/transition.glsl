layout(std140) uniform Transition {
    mat4 InverseViewProjection;
    mat4 ViewProjection;
    vec4 Camera;
    vec4 Phase;
    vec4 Screen;
    vec4 Effects;
};
