package hyro.music.bish4l.ui.screens.onboarding

/**
 * Folds of chrome with pink on their undersides, as an AGSL shader. It is one long piece of metal:
 * `P` slides along it, one step per screen. Approved in `docs/onboarding/mockup-3.html`.
 *
 * R: size in px. U: how many px one unit of the drawing takes. T: seconds. P: step. L: how the phone leans.
 */
internal const val CHROME = """
uniform float2 R;
uniform float U;
uniform float T;
uniform float P;
uniform float2 L;

float h1(vec2 p) {
    p=fract(p*vec2(123.34,456.21));
    p+=dot(p,p+45.32);
    return fract(p.x*p.y);
}

float ns(vec2 p) {
    vec2 i=floor(p),f=fract(p);
    f=f*f*f*(f*(f*6.-15.)+10.);
    return mix(mix(h1(i),h1(i+vec2(1,0)),f.x),mix(h1(i+vec2(0,1)),h1(i+1.),f.x),f.y);
}

mat2 rot(float a) {
    float c=cos(a),s=sin(a);
    return mat2(c,s,-s,c);
}

float body(vec2 p) {
    vec2 q=p;
    q.x+=.20*sin(q.y*3.4+T*.13)+.10*sin(q.y*7.3-T*.17+1.);
    q.y+=.10*sin(q.x*6.+T*.15);
    return .5+.5*sin(q.x*2.9+q.y*1.5+.8*sin(q.y*2.1-T*.07));
}

half4 main(float2 f) {
    vec2 p=(f-.5*R)/U;
    p.y=-p.y;
    float g=h1(f+fract(T)*61.);
    vec3 c;
    p.x+=P*.58;
    p.y+=.05*sin(P*1.3);
    vec2 e=vec2(.012,0.);
    float b=body(p);
    vec2 gr=vec2(body(p+e.xy)-body(p-e.xy),body(p+e.yx)-body(p-e.yx));
    gr/=max(length(gr),.02);
    float rd=smoothstep(.27,.72,b),m=smoothstep(.27,.295,b);
    vec2 q=rot(-.52)*p;
    q*=vec2(1.2,3.1);
    q+=.52*vec2(sin(q.y*1.2+T*.17),sin(q.x*1.9-T*.14+1.));
    q+=.24*vec2(sin(q.y*2.7-T*.12+2.),sin(q.x*3.3+T*.12));
    float ph=q.y*2.5+.7*sin(q.x*1.3)+(1.-rd)*2.6*(gr.y*-.8+.5*gr.x) + dot(L, vec2(.9, .7));
    float s=.5+.5*sin(ph);
    float hi=smoothstep(.52,.98,s),mid=smoothstep(.05,.62,s);
    c=mix(vec3(.018,.019,.022),vec3(.33,.345,.37),mid);
    c=mix(c,vec3(.95,.965,.98),hi);
    float sheen=ns(q*1.3+9.);
    c*=.70+.42*sheen;
    c*=mix(.30,1.,smoothstep(0.,.55,rd));
    float under=(1.-smoothstep(.0,.62,rd))*smoothstep(-.05,.75,gr.y-.25*gr.x);
    c=mix(c,vec3(.90,.60,.56)*(.55+.5*s),under*.85);
    float upper=(1.-smoothstep(.0,.22,rd))*smoothstep(.1,.9,-gr.y);
    c+=upper*.42;
    float lm=dot(c,vec3(.33));
    c*=1.+(g-.5)*.42*(1.-smoothstep(.35,.95,lm));
    c*=m;
    return half4(half3(clamp(c,0.,1.)),1.);
}
"""
