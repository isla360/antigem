(function () {
  "use strict";

  var THEMES = {
    cyan: {
      accent: 0x22d3ee,
      accentHex: "#22d3ee",
      secondary: 0x3b82f6,
      suit: 0x16243b,
      trim: 0x22d3ee,
      skin: 0xf1c2a0,
      hair: 0x131b2e,
      screenBg: "#071426"
    },
    violet: {
      accent: 0xa855f7,
      accentHex: "#a855f7",
      secondary: 0xec4899,
      suit: 0x231738,
      trim: 0xa855f7,
      skin: 0xf1c2a0,
      hair: 0x1b1230,
      screenBg: "#150a28"
    },
    emerald: {
      accent: 0x22c55e,
      accentHex: "#22c55e",
      secondary: 0x14b8a6,
      suit: 0x0f2922,
      trim: 0x22c55e,
      skin: 0xf1c2a0,
      hair: 0x0e1f1a,
      screenBg: "#061d14"
    },
    gold: {
      accent: 0xf59e0b,
      accentHex: "#f59e0b",
      secondary: 0xef4444,
      suit: 0x2a1814,
      trim: 0xfbbf24,
      skin: 0xf1c2a0,
      hair: 0x1e1612,
      screenBg: "#1e1206"
    }
  };

  var state = {
    pose: "IDLE",
    level: 0,
    micLevel: 0,
    theme: "cyan",
    compact: true,
    paused: false,
    status: ""
  };

  var smooth = {
    level: 0,
    mic: 0,
    desk: 0,
    globe: 0,
    lean: 0,
    talkEnergy: 0,
    wave: 0,
    lookX: 0,
    lookY: 0,
    mouthOpen: 0,
    camZ: 2.6,
    camY: 0.56
  };

  var container = document.getElementById("stage");
  var rafId = null;
  var lastFrameMs = 0;
  var lastCanvasDrawMs = 0;
  var elapsed = 0;
  var blinkValue = 1;
  var nextBlinkAt = 2.4;

  function clamp(v, lo, hi) {
    return v < lo ? lo : v > hi ? hi : v;
  }

  function lerp(a, b, t) {
    return a + (b - a) * t;
  }

  function currentTheme() {
    return THEMES[state.theme] || THEMES.cyan;
  }

  // ------------------------------------------------------------------ 2D Fallback
  function initFallback2D() {
    var canvas = document.createElement("canvas");
    canvas.style.width = "100%";
    canvas.style.height = "100%";
    container.innerHTML = "";
    container.appendChild(canvas);
    var ctx = canvas.getContext("2d");

    function resize() {
      var dpr = Math.min(window.devicePixelRatio || 1, 2);
      var w = Math.max(1, container.clientWidth || window.innerWidth || 240);
      var h = Math.max(1, container.clientHeight || window.innerHeight || 240);
      canvas.width = Math.floor(w * dpr);
      canvas.height = Math.floor(h * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }
    resize();
    window.addEventListener("resize", resize);

    function drawFrame(now) {
      if (state.paused || document.hidden) {
        rafId = null;
        return;
      }
      var interval = state.pose === "IDLE" ? 50 : 20;
      if (now - lastFrameMs < interval) {
        rafId = requestAnimationFrame(drawFrame);
        return;
      }
      var dt = Math.min(0.05, Math.max(0.008, (now - (lastFrameMs || now)) / 1000));
      lastFrameMs = now;
      elapsed += dt;

      var th = currentTheme();
      var w = container.clientWidth || window.innerWidth || 240;
      var h = container.clientHeight || window.innerHeight || 240;
      var cx = w * 0.5;
      var cy = h * 0.54;
      var sc = Math.min(w, h) * 0.0042;

      smooth.level = lerp(smooth.level, clamp(state.level, 0, 1), 0.35);
      var speaking = state.pose === "SPEAKING";
      var working = state.pose === "WORKING_LAPTOP" || state.pose === "SEARCHING_WEB";
      var mouth = speaking ? clamp(0.18 + smooth.level * 0.85 + Math.sin(elapsed * 22) * 0.12, 0.08, 1) : 0.04;

      ctx.clearRect(0, 0, w, h);
      ctx.save();
      ctx.translate(cx, cy + Math.sin(elapsed * 2.2) * 3 * sc);
      ctx.scale(sc, sc);

      // Halo
      ctx.beginPath();
      ctx.arc(0, -10, 96 + (speaking ? smooth.level * 14 : 0), 0, Math.PI * 2);
      ctx.strokeStyle = th.accentHex;
      ctx.globalAlpha = speaking || state.pose === "LISTENING" ? 0.55 : 0.25;
      ctx.lineWidth = 4;
      ctx.stroke();
      ctx.globalAlpha = 1;

      // Torso
      ctx.fillStyle = "#16243b";
      ctx.beginPath();
      ctx.roundRect(-42, 26, 84, 62, 22);
      ctx.fill();
      ctx.strokeStyle = th.accentHex;
      ctx.lineWidth = 2.5;
      ctx.stroke();

      // Head
      ctx.fillStyle = "#f1c2a0";
      ctx.beginPath();
      ctx.arc(0, -18, 42, 0, Math.PI * 2);
      ctx.fill();

      // Hair crest
      ctx.fillStyle = "#131b2e";
      ctx.beginPath();
      ctx.arc(0, -32, 42, Math.PI, Math.PI * 2);
      ctx.fill();

      // Eyes
      ctx.fillStyle = th.accentHex;
      ctx.beginPath();
      ctx.arc(-15, -20, 6, 0, Math.PI * 2);
      ctx.arc(15, -20, 6, 0, Math.PI * 2);
      ctx.fill();

      // Mouth
      ctx.fillStyle = "#4c1d24";
      ctx.beginPath();
      ctx.roundRect(-11, 2, 22, 4 + mouth * 16, 6);
      ctx.fill();

      if (working) {
        // Laptop
        ctx.fillStyle = "#1e293b";
        ctx.strokeStyle = th.accentHex;
        ctx.lineWidth = 2;
        ctx.beginPath();
        ctx.roundRect(-48, 46, 96, 48, 8);
        ctx.fill();
        ctx.stroke();
        ctx.fillStyle = th.accentHex;
        ctx.fillRect(-34, 58, 68, 4);
        ctx.fillRect(-34, 68, 44, 4);
      }

      ctx.restore();
      rafId = requestAnimationFrame(drawFrame);
    }

    window.jarvis3d = {
      update: function (next) {
        if (!next || typeof next !== "object") return;
        for (var k in next) {
          if (Object.prototype.hasOwnProperty.call(next, k)) state[k] = next[k];
        }
        if (!state.paused && !document.hidden && !rafId) {
          lastFrameMs = performance.now();
          rafId = requestAnimationFrame(drawFrame);
        }
      }
    };
    rafId = requestAnimationFrame(drawFrame);
  }

  if (typeof THREE === "undefined") {
    initFallback2D();
    return;
  }

  // ------------------------------------------------------------------ Three.js Scene
  var renderer;
  try {
    renderer = new THREE.WebGLRenderer({
      alpha: true,
      antialias: true,
      powerPreference: "low-power",
      premultipliedAlpha: true
    });
  } catch (err) {
    initFallback2D();
    return;
  }

  if (!renderer || !renderer.getContext()) {
    initFallback2D();
    return;
  }

  renderer.setClearColor(0x000000, 0);
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
  if (THREE.SRGBColorSpace) {
    renderer.outputColorSpace = THREE.SRGBColorSpace;
  }
  container.appendChild(renderer.domElement);

  var scene = new THREE.Scene();
  var camera = new THREE.PerspectiveCamera(34, 1, 0.1, 30);
  camera.position.set(0, 0.56, 2.65);

  function resizeThree() {
    var w = Math.max(1, container.clientWidth || window.innerWidth || 200);
    var h = Math.max(1, container.clientHeight || window.innerHeight || 200);
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
    renderer.setSize(w, h, false);
  }
  resizeThree();
  window.addEventListener("resize", resizeThree);
  if (typeof ResizeObserver !== "undefined") {
    new ResizeObserver(resizeThree).observe(container);
  }

  // Lighting
  var hemi = new THREE.HemisphereLight(0xdbeafe, 0x0f172a, 1.35);
  scene.add(hemi);

  var keyLight = new THREE.DirectionalLight(0xffffff, 1.65);
  keyLight.position.set(1.6, 2.4, 2.8);
  scene.add(keyLight);

  var rimLight = new THREE.DirectionalLight(0x22d3ee, 1.25);
  rimLight.position.set(-2.2, 1.5, -1.6);
  scene.add(rimLight);

  var screenLight = new THREE.PointLight(0x22d3ee, 0, 2.4);
  screenLight.position.set(0, 0.25, 0.62);
  scene.add(screenLight);

  // Materials
  var th0 = currentTheme();
  var skinMat = new THREE.MeshStandardMaterial({ color: th0.skin, roughness: 0.52, metalness: 0.04 });
  var hairMat = new THREE.MeshStandardMaterial({ color: th0.hair, roughness: 0.45, metalness: 0.18 });
  var suitMat = new THREE.MeshStandardMaterial({ color: th0.suit, roughness: 0.42, metalness: 0.28 });
  var suitDarkMat = new THREE.MeshStandardMaterial({ color: 0x0b1220, roughness: 0.5, metalness: 0.35 });
  var metalMat = new THREE.MeshStandardMaterial({ color: 0x94a3b8, roughness: 0.28, metalness: 0.78 });
  var accentMat = new THREE.MeshStandardMaterial({
    color: th0.accent,
    emissive: th0.accent,
    emissiveIntensity: 0.85,
    roughness: 0.25,
    metalness: 0.3
  });
  var scleraMat = new THREE.MeshStandardMaterial({ color: 0xf8fafc, roughness: 0.2, metalness: 0.05 });
  var irisMat = new THREE.MeshStandardMaterial({
    color: th0.accent,
    emissive: th0.accent,
    emissiveIntensity: 0.65,
    roughness: 0.2
  });
  var pupilMat = new THREE.MeshStandardMaterial({ color: 0x050811, roughness: 0.1 });
  var lipMat = new THREE.MeshStandardMaterial({ color: 0xd07b6e, roughness: 0.45, metalness: 0.05 });
  var mouthInnerMat = new THREE.MeshStandardMaterial({
    color: 0x300d17,
    emissive: 0x12040a,
    emissiveIntensity: 0.5,
    roughness: 0.8
  });

  // Root group
  var rootGroup = new THREE.Group();
  scene.add(rootGroup);

  // Audio / status halo behind avatar
  var haloGroup = new THREE.Group();
  haloGroup.position.set(0, 0.55, -0.35);
  rootGroup.add(haloGroup);

  var haloRingMat = new THREE.MeshBasicMaterial({
    color: th0.accent,
    transparent: true,
    opacity: 0.35
  });
  var haloRing = new THREE.Mesh(new THREE.TorusGeometry(0.74, 0.016, 12, 64), haloRingMat);
  haloGroup.add(haloRing);

  var haloArcMat = new THREE.MeshBasicMaterial({
    color: th0.secondary,
    transparent: true,
    opacity: 0.55
  });
  var haloArc = new THREE.Mesh(new THREE.TorusGeometry(0.84, 0.014, 10, 48, Math.PI * 0.65), haloArcMat);
  haloGroup.add(haloArc);

  // Body hierarchy
  var bodyPivot = new THREE.Group();
  bodyPivot.position.set(0, -0.1, 0);
  rootGroup.add(bodyPivot);

  var torsoGroup = new THREE.Group();
  torsoGroup.position.set(0, 0.24, 0);
  bodyPivot.add(torsoGroup);

  // Futuristic jacket torso
  var chest = new THREE.Mesh(new THREE.CylinderGeometry(0.24, 0.21, 0.44, 24), suitMat);
  chest.scale.set(1.18, 1, 0.78);
  torsoGroup.add(chest);

  // Shoulders pad
  var shoulderBar = new THREE.Mesh(new THREE.CapsuleGeometry(0.085, 0.38, 8, 16), suitDarkMat);
  shoulderBar.rotation.z = Math.PI * 0.5;
  shoulderBar.position.set(0, 0.16, 0);
  torsoGroup.add(shoulderBar);

  // Collar
  var collar = new THREE.Mesh(new THREE.TorusGeometry(0.145, 0.032, 10, 24, Math.PI * 1.45), suitDarkMat);
  collar.rotation.x = Math.PI * 0.5;
  collar.rotation.z = -Math.PI * 0.22;
  collar.position.set(0, 0.23, 0.01);
  torsoGroup.add(collar);

  // Chest Arc Core emblem
  var arcOuter = new THREE.Mesh(new THREE.TorusGeometry(0.055, 0.011, 10, 24), accentMat);
  arcOuter.position.set(0, 0.08, 0.185);
  torsoGroup.add(arcOuter);
  var arcInner = new THREE.Mesh(new THREE.CircleGeometry(0.036, 20), accentMat);
  arcInner.position.set(0, 0.08, 0.186);
  torsoGroup.add(arcInner);

  // Neck & Head
  var neckGroup = new THREE.Group();
  neckGroup.position.set(0, 0.24, 0);
  torsoGroup.add(neckGroup);

  var neck = new THREE.Mesh(new THREE.CylinderGeometry(0.068, 0.078, 0.12, 16), skinMat);
  neck.position.set(0, 0.05, 0);
  neckGroup.add(neck);

  var headGroup = new THREE.Group();
  headGroup.position.set(0, 0.28, 0.02);
  neckGroup.add(headGroup);

  // Head cranium
  var headMesh = new THREE.Mesh(new THREE.SphereGeometry(0.245, 32, 28), skinMat);
  headMesh.scale.set(0.95, 1.07, 0.96);
  headGroup.add(headMesh);

  // Subtle nose
  var nose = new THREE.Mesh(new THREE.ConeGeometry(0.022, 0.055, 10), skinMat);
  nose.rotation.x = Math.PI * 0.42;
  nose.position.set(0, -0.01, 0.235);
  headGroup.add(nose);

  // Stylized swept hair & cyber crest
  var hairCap = new THREE.Mesh(new THREE.SphereGeometry(0.256, 28, 22, 0, Math.PI * 2, 0, Math.PI * 0.56), hairMat);
  hairCap.position.set(0, 0.02, -0.01);
  hairCap.rotation.x = -0.22;
  headGroup.add(hairCap);

  var hairTuft = new THREE.Mesh(new THREE.ConeGeometry(0.085, 0.18, 12), hairMat);
  hairTuft.rotation.x = 0.85;
  hairTuft.rotation.z = -0.25;
  hairTuft.position.set(0.04, 0.23, 0.12);
  headGroup.add(hairTuft);

  // Wireless futuristic headset
  var headband = new THREE.Mesh(new THREE.TorusGeometry(0.262, 0.018, 10, 32, Math.PI * 1.06), suitDarkMat);
  headband.rotation.z = -0.09;
  headband.position.set(0, 0.02, -0.01);
  headGroup.add(headband);

  function makeEarCup(side) {
    var g = new THREE.Group();
    g.position.set(side * 0.245, 0.0, -0.01);
    var cup = new THREE.Mesh(new THREE.CylinderGeometry(0.068, 0.068, 0.045, 18), suitDarkMat);
    cup.rotation.z = Math.PI * 0.5;
    g.add(cup);
    var ring = new THREE.Mesh(new THREE.TorusGeometry(0.052, 0.009, 8, 20), accentMat);
    ring.rotation.y = Math.PI * 0.5;
    ring.position.x = side * 0.024;
    g.add(ring);
    return g;
  }
  headGroup.add(makeEarCup(-1));
  headGroup.add(makeEarCup(1));

  // Mic boom on left earcup
  var micBoom = new THREE.Mesh(new THREE.CylinderGeometry(0.007, 0.007, 0.17, 8), metalMat);
  micBoom.position.set(-0.21, -0.09, 0.1);
  micBoom.rotation.z = -0.65;
  micBoom.rotation.x = 0.72;
  headGroup.add(micBoom);
  var micTip = new THREE.Mesh(new THREE.SphereGeometry(0.016, 10, 10), accentMat);
  micTip.position.set(-0.14, -0.14, 0.18);
  headGroup.add(micTip);

  // Expressive Eyes + Eyelids + Eyebrows
  function makeEye(xPos) {
    var eyeGroup = new THREE.Group();
    eyeGroup.position.set(xPos, 0.032, 0.205);

    var sclera = new THREE.Mesh(new THREE.SphereGeometry(0.044, 16, 14), scleraMat);
    sclera.scale.set(1.05, 1.0, 0.55);
    eyeGroup.add(sclera);

    var irisPivot = new THREE.Group();
    eyeGroup.add(irisPivot);

    var iris = new THREE.Mesh(new THREE.CircleGeometry(0.024, 18), irisMat);
    iris.position.set(0, 0, 0.025);
    irisPivot.add(iris);

    var pupil = new THREE.Mesh(new THREE.CircleGeometry(0.012, 14), pupilMat);
    pupil.position.set(0, 0, 0.027);
    irisPivot.add(pupil);

    var glint = new THREE.Mesh(new THREE.CircleGeometry(0.005, 10), scleraMat);
    glint.position.set(-0.008, 0.008, 0.028);
    irisPivot.add(glint);

    // Eyelid shutter
    var lid = new THREE.Mesh(
      new THREE.SphereGeometry(0.047, 16, 12, 0, Math.PI * 2, 0, Math.PI * 0.52),
      skinMat
    );
    lid.scale.set(1.08, 1.02, 0.62);
    lid.rotation.x = -Math.PI * 0.48;
    eyeGroup.add(lid);

    return { group: eyeGroup, irisPivot: irisPivot, lid: lid };
  }
  var leftEye = makeEye(-0.088);
  var rightEye = makeEye(0.088);
  headGroup.add(leftEye.group);
  headGroup.add(rightEye.group);

  var leftBrow = new THREE.Mesh(new THREE.BoxGeometry(0.072, 0.015, 0.018), hairMat);
  leftBrow.position.set(-0.088, 0.095, 0.215);
  headGroup.add(leftBrow);
  var rightBrow = new THREE.Mesh(new THREE.BoxGeometry(0.072, 0.015, 0.018), hairMat);
  rightBrow.position.set(0.088, 0.095, 0.215);
  headGroup.add(rightBrow);

  // Articulated 3D Mouth & Jaw
  var mouthGroup = new THREE.Group();
  mouthGroup.position.set(0, -0.098, 0.205);
  headGroup.add(mouthGroup);

  var upperLip = new THREE.Mesh(new THREE.CapsuleGeometry(0.011, 0.056, 6, 12), lipMat);
  upperLip.rotation.z = Math.PI * 0.5;
  upperLip.position.set(0, 0.011, 0.012);
  mouthGroup.add(upperLip);

  var mouthCavity = new THREE.Mesh(new THREE.SphereGeometry(0.032, 16, 12), mouthInnerMat);
  mouthCavity.scale.set(1.15, 0.16, 0.45);
  mouthCavity.position.set(0, -0.002, 0.003);
  mouthGroup.add(mouthCavity);

  var voiceBar = new THREE.Mesh(new THREE.BoxGeometry(0.044, 0.007, 0.012), accentMat);
  voiceBar.position.set(0, -0.002, 0.014);
  mouthGroup.add(voiceBar);

  var jawGroup = new THREE.Group();
  jawGroup.position.set(0, 0.002, -0.02);
  mouthGroup.add(jawGroup);

  var lowerLip = new THREE.Mesh(new THREE.CapsuleGeometry(0.012, 0.052, 6, 12), lipMat);
  lowerLip.rotation.z = Math.PI * 0.5;
  lowerLip.position.set(0, -0.012, 0.032);
  jawGroup.add(lowerLip);

  var chin = new THREE.Mesh(new THREE.SphereGeometry(0.068, 16, 12), skinMat);
  chin.scale.set(1.15, 0.65, 0.85);
  chin.position.set(0, -0.062, -0.005);
  jawGroup.add(chin);

  // Articulated Arms
  function makeArm(side) {
    var shoulder = new THREE.Group();
    shoulder.position.set(side * 0.285, 0.16, 0);
    torsoGroup.add(shoulder);

    var shoulderJoint = new THREE.Mesh(new THREE.SphereGeometry(0.066, 14, 12), suitDarkMat);
    shoulder.add(shoulderJoint);

    var upperArm = new THREE.Mesh(new THREE.CapsuleGeometry(0.048, 0.19, 8, 12), suitMat);
    upperArm.position.set(0, -0.12, 0);
    shoulder.add(upperArm);

    var elbow = new THREE.Group();
    elbow.position.set(0, -0.24, 0);
    shoulder.add(elbow);

    var elbowJoint = new THREE.Mesh(new THREE.SphereGeometry(0.046, 12, 10), suitDarkMat);
    elbow.add(elbowJoint);

    var forearm = new THREE.Mesh(new THREE.CapsuleGeometry(0.04, 0.17, 8, 12), suitDarkMat);
    forearm.position.set(0, -0.11, 0);
    elbow.add(forearm);

    var hand = new THREE.Mesh(new THREE.SphereGeometry(0.044, 12, 10), skinMat);
    hand.scale.set(0.95, 1.12, 0.72);
    hand.position.set(0, -0.22, 0.01);
    elbow.add(hand);

    var wristRing = new THREE.Mesh(new THREE.TorusGeometry(0.042, 0.006, 6, 16), accentMat);
    wristRing.rotation.x = Math.PI * 0.5;
    wristRing.position.set(0, -0.18, 0);
    elbow.add(wristRing);

    return { shoulder: shoulder, elbow: elbow };
  }
  var leftArm = makeArm(-1);
  var rightArm = makeArm(1);

  // ------------------------------------------------------------------ 3D Laptop Desk & Holographic Search Globe
  var deskGroup = new THREE.Group();
  deskGroup.position.set(0, -0.02, 0.42);
  rootGroup.add(deskGroup);

  var deskPadMat = new THREE.MeshStandardMaterial({
    color: 0x0f172a,
    roughness: 0.35,
    metalness: 0.6,
    transparent: true,
    opacity: 0.88
  });
  var deskPad = new THREE.Mesh(new THREE.BoxGeometry(0.92, 0.024, 0.5), deskPadMat);
  deskPad.position.set(0, -0.03, 0);
  deskGroup.add(deskPad);

  var deskRim = new THREE.Mesh(new THREE.BoxGeometry(0.94, 0.008, 0.52), accentMat);
  deskRim.position.set(0, -0.038, 0);
  deskGroup.add(deskRim);

  // Laptop Base
  var laptopBase = new THREE.Mesh(new THREE.BoxGeometry(0.56, 0.022, 0.36), metalMat);
  laptopBase.position.set(0, -0.006, 0.01);
  deskGroup.add(laptopBase);

  var keyboardGlow = new THREE.Mesh(new THREE.PlaneGeometry(0.46, 0.2), accentMat);
  keyboardGlow.rotation.x = -Math.PI * 0.5;
  keyboardGlow.position.set(0, 0.007, -0.02);
  deskGroup.add(keyboardGlow);

  // Laptop Screen CanvasTexture
  var screenCanvas = document.createElement("canvas");
  screenCanvas.width = 256;
  screenCanvas.height = 160;
  var screenCtx = screenCanvas.getContext("2d");
  var screenTex = new THREE.CanvasTexture(screenCanvas);
  if (THREE.SRGBColorSpace) screenTex.colorSpace = THREE.SRGBColorSpace;

  var screenLidGroup = new THREE.Group();
  screenLidGroup.position.set(0, 0.005, 0.18);
  screenLidGroup.rotation.x = 0.32;
  deskGroup.add(screenLidGroup);

  var lidBack = new THREE.Mesh(new THREE.BoxGeometry(0.56, 0.35, 0.018), suitDarkMat);
  lidBack.position.set(0, 0.175, 0);
  screenLidGroup.add(lidBack);

  var lidLogo = new THREE.Mesh(new THREE.CircleGeometry(0.032, 18), accentMat);
  lidLogo.position.set(0, 0.175, 0.011);
  screenLidGroup.add(lidLogo);

  var screenDisplayMat = new THREE.MeshBasicMaterial({ map: screenTex });
  var screenPlane = new THREE.Mesh(new THREE.PlaneGeometry(0.51, 0.3), screenDisplayMat);
  screenPlane.rotation.y = Math.PI;
  screenPlane.position.set(0, 0.175, -0.011);
  screenLidGroup.add(screenPlane);

  // Web Search Holographic Globe (appears above laptop in SEARCHING_WEB)
  var holoGroup = new THREE.Group();
  holoGroup.position.set(0, 0.56, 0.05);
  deskGroup.add(holoGroup);

  var globeWireMat = new THREE.MeshBasicMaterial({
    color: th0.accent,
    wireframe: true,
    transparent: true,
    opacity: 0.78
  });
  var holoGlobe = new THREE.Mesh(new THREE.IcosahedronGeometry(0.145, 1), globeWireMat);
  holoGroup.add(holoGlobe);

  var orbitRing1 = new THREE.Mesh(
    new THREE.TorusGeometry(0.21, 0.007, 8, 36),
    new THREE.MeshBasicMaterial({ color: th0.secondary, transparent: true, opacity: 0.75 })
  );
  orbitRing1.rotation.x = 1.1;
  holoGroup.add(orbitRing1);

  var dataNode = new THREE.Mesh(new THREE.BoxGeometry(0.042, 0.03, 0.008), accentMat);
  dataNode.position.set(0.21, 0, 0);
  orbitRing1.add(dataNode);

  function redrawLaptopScreen(tSec) {
    var th = currentTheme();
    var ctx = screenCtx;
    var W = screenCanvas.width;
    var H = screenCanvas.height;

    ctx.fillStyle = th.screenBg;
    ctx.fillRect(0, 0, W, H);

    // Header bar
    ctx.fillStyle = th.accentHex;
    ctx.globalAlpha = 0.22;
    ctx.fillRect(0, 0, W, 24);
    ctx.globalAlpha = 1;
    ctx.font = "bold 12px monospace";
    ctx.fillStyle = th.accentHex;
    var headerTitle = state.pose === "SEARCHING_WEB" ? "NET SEARCH // LIVE" : "WORKSPACE // ACTIVE";
    ctx.fillText(headerTitle, 10, 16);

    if (state.pose === "SEARCHING_WEB") {
      // Search bar
      ctx.strokeStyle = th.accentHex;
      ctx.lineWidth = 1.5;
      ctx.strokeRect(10, 32, W - 20, 20);
      ctx.fillStyle = "#e2e8f0";
      ctx.font = "11px sans-serif";
      var qText = (state.status || "Searching web & docs...").slice(0, 28);
      ctx.fillText(qText, 16, 46);

      // Animated search result cards
      for (var r = 0; r < 3; r++) {
        var y = 62 + r * 28;
        var pulse = 0.4 + 0.35 * Math.sin(tSec * 4 - r * 0.9);
        ctx.fillStyle = "rgba(255,255,255,0.08)";
        ctx.fillRect(10, y, W - 20, 22);
        ctx.fillStyle = th.accentHex;
        ctx.globalAlpha = pulse;
        ctx.fillRect(16, y + 6, 90 + ((r * 37) % 80), 4);
        ctx.globalAlpha = 0.55;
        ctx.fillStyle = "#94a3b8";
        ctx.fillRect(16, y + 14, 160 - r * 20, 3);
        ctx.globalAlpha = 1;
      }
    } else {
      // Scrolling code / build output lines
      var scroll = (tSec * 24) % 16;
      for (var i = 0; i < 6; i++) {
        var ly = 36 + i * 16 - (scroll % 16) * 0.3;
        var w1 = 44 + ((i * 53 + Math.floor(tSec * 2) * 19) % 110);
        ctx.fillStyle = i % 2 === 0 ? th.accentHex : "#e2e8f0";
        ctx.globalAlpha = 0.85;
        ctx.fillRect(14, ly, w1, 5);
        ctx.fillStyle = "#64748b";
        ctx.globalAlpha = 0.6;
        ctx.fillRect(20 + w1, ly, 36, 5);
      }
      ctx.globalAlpha = 1;
      // Progress bar
      var prog = (Math.sin(tSec * 2.2) * 0.5 + 0.5) * (W - 24);
      ctx.fillStyle = "rgba(255,255,255,0.12)";
      ctx.fillRect(12, H - 22, W - 24, 8);
      ctx.fillStyle = th.accentHex;
      ctx.fillRect(12, H - 22, prog, 8);
    }
    screenTex.needsUpdate = true;
  }

  function applyThemeColors() {
    var th = currentTheme();
    accentMat.color.setHex(th.accent);
    accentMat.emissive.setHex(th.accent);
    irisMat.color.setHex(th.accent);
    irisMat.emissive.setHex(th.accent);
    suitMat.color.setHex(th.suit);
    hairMat.color.setHex(th.hair);
    rimLight.color.setHex(th.accent);
    screenLight.color.setHex(th.accent);
    haloRingMat.color.setHex(th.accent);
    haloArcMat.color.setHex(th.secondary);
    globeWireMat.color.setHex(th.accent);
  }

  function animate(now) {
    if (state.paused || document.hidden) {
      rafId = null;
      return;
    }
    var pose = state.pose || "IDLE";
    var transitioning =
      smooth.desk > 0.02 && smooth.desk < 0.98 ||
      smooth.globe > 0.02 && smooth.globe < 0.98 ||
      smooth.wave > 0.02;
    var minInterval = pose === "IDLE" && !transitioning ? 48 : 16;
    if (now - lastFrameMs < minInterval) {
      rafId = requestAnimationFrame(animate);
      return;
    }

    var dt = clamp((now - (lastFrameMs || now)) / 1000, 0.008, 0.05);
    lastFrameMs = now;
    elapsed += dt;

    var isSpeaking = pose === "SPEAKING";
    var isListening = pose === "LISTENING";
    var isLaptop = pose === "WORKING_LAPTOP" || pose === "SEARCHING_WEB";
    var isSearching = pose === "SEARCHING_WEB";
    var isDone = pose === "ALERT_DONE";

    smooth.level = lerp(smooth.level, isSpeaking ? clamp(state.level, 0, 1) : 0, 0.36);
    smooth.mic = lerp(smooth.mic, isListening ? clamp(state.micLevel, 0, 1) : 0, 0.32);
    smooth.desk = lerp(smooth.desk, isLaptop ? 1 : 0, 0.14);
    smooth.globe = lerp(smooth.globe, isSearching ? 1 : 0, 0.14);
    smooth.wave = lerp(smooth.wave, isDone ? 1 : 0, 0.16);
    smooth.lean = lerp(smooth.lean, isLaptop ? 0.22 : isListening ? -0.07 : 0, 0.12);

    // Camera framing smoothly pulls back slightly when laptop desk is visible
    var targetCamZ = state.compact ? (isLaptop ? 2.95 : 2.38) : (isLaptop ? 3.25 : 2.85);
    var targetCamY = state.compact ? (isLaptop ? 0.5 : 0.62) : (isLaptop ? 0.48 : 0.56);
    smooth.camZ = lerp(smooth.camZ, targetCamZ, 0.1);
    smooth.camY = lerp(smooth.camY, targetCamY, 0.1);
    camera.position.set(0, smooth.camY, smooth.camZ);
    camera.lookAt(0, isLaptop ? 0.34 : 0.44, 0);

    // Blink logic
    if (elapsed >= nextBlinkAt) {
      var bt = elapsed - nextBlinkAt;
      if (bt < 0.07) blinkValue = 1 - bt / 0.07;
      else if (bt < 0.15) blinkValue = (bt - 0.07) / 0.08;
      else {
        blinkValue = 1;
        nextBlinkAt = elapsed + 2.6 + Math.random() * 2.5;
      }
    } else {
      blinkValue = 1;
    }

    // Breathing + float
    bodyPivot.position.y = -0.1 + Math.sin(elapsed * 2.1) * 0.018;
    torsoGroup.rotation.x = smooth.lean;
    torsoGroup.rotation.y = isSpeaking ? Math.sin(elapsed * 1.4) * 0.06 : isLaptop ? Math.sin(elapsed * 0.9) * 0.04 : Math.sin(elapsed * 0.7) * 0.03;

    // Head & Eye gaze
    var targetLookX = isLaptop ? Math.sin(elapsed * 3.4) * 0.22 : isListening ? 0 : Math.sin(elapsed * 0.8) * 0.16;
    var targetLookY = isLaptop ? -0.24 : isListening ? 0.06 : 0.02;
    smooth.lookX = lerp(smooth.lookX, targetLookX, 0.12);
    smooth.lookY = lerp(smooth.lookY, targetLookY, 0.12);

    headGroup.rotation.y = smooth.lookX * 0.75 + (isSpeaking ? Math.sin(elapsed * 2.6) * 0.06 : 0);
    headGroup.rotation.x = -smooth.lookY * 0.75 + (isListening ? Math.sin(elapsed * 2.4) * 0.04 : 0);
    headGroup.rotation.z = isListening ? 0.07 : isDone ? -0.06 : 0;

    leftEye.irisPivot.rotation.y = smooth.lookX * 0.55;
    rightEye.irisPivot.rotation.y = smooth.lookX * 0.55;
    leftEye.irisPivot.rotation.x = -smooth.lookY * 0.4;
    rightEye.irisPivot.rotation.x = -smooth.lookY * 0.4;

    var lidAngle = lerp(-Math.PI * 0.05, -Math.PI * 0.48, clamp(blinkValue, 0.02, 1));
    leftEye.lid.rotation.x = lidAngle;
    rightEye.lid.rotation.x = lidAngle;

    // Eyebrows
    var browY = isListening ? 0.103 : isDone ? 0.106 : isLaptop ? 0.088 : 0.095;
    leftBrow.position.y = lerp(leftBrow.position.y, browY, 0.2);
    rightBrow.position.y = lerp(rightBrow.position.y, browY, 0.2);
    leftBrow.rotation.z = isLaptop ? -0.14 : isDone ? 0.12 : 0.04;
    rightBrow.rotation.z = isLaptop ? 0.14 : isDone ? -0.12 : -0.04;

    // Mouth & Jaw Lip-Sync
    var targetMouth = 0;
    if (isSpeaking) {
      var cadence = Math.abs(Math.sin(elapsed * 16.5)) * 0.35 + Math.abs(Math.sin(elapsed * 9.2)) * 0.25;
      targetMouth = clamp(0.16 + smooth.level * 0.75 + cadence * (0.35 + smooth.level * 0.65), 0.12, 1.0);
    } else if (isListening) {
      targetMouth = 0.04;
    } else if (isDone) {
      targetMouth = 0.12;
    }
    smooth.mouthOpen = lerp(smooth.mouthOpen, targetMouth, 0.42);

    jawGroup.rotation.x = smooth.mouthOpen * 0.38;
    jawGroup.position.y = 0.002 - smooth.mouthOpen * 0.028;
    mouthCavity.scale.set(
      1.12 - smooth.mouthOpen * 0.14,
      0.16 + smooth.mouthOpen * 0.85,
      0.45
    );
    voiceBar.visible = isSpeaking && smooth.mouthOpen > 0.12;
    voiceBar.scale.x = 0.6 + smooth.mouthOpen * 0.75;
    voiceBar.scale.y = 0.8 + smooth.mouthOpen * 1.4;

    // Arms animation (Idle / Speaking / Typing on Laptop / Waving)
    var lShX = 0.08, lShZ = -0.16, lElX = -0.22;
    var rShX = 0.08, rShZ = 0.16, rElX = -0.22;

    if (isSpeaking) {
      lShX = -0.28 + Math.sin(elapsed * 3.4) * 0.16;
      lShZ = -0.22 - Math.cos(elapsed * 2.5) * 0.08;
      lElX = -0.78 + Math.sin(elapsed * 4.1) * 0.22;
      rShX = -0.32 + Math.cos(elapsed * 3.1) * 0.18;
      rShZ = 0.22 + Math.sin(elapsed * 2.8) * 0.08;
      rElX = -0.82 + Math.cos(elapsed * 3.8) * 0.24;
    }
    if (smooth.desk > 0.02) {
      var typeL = Math.sin(elapsed * 18) * 0.14;
      var typeR = Math.cos(elapsed * 19.5) * 0.14;
      lShX = lerp(lShX, -0.72 + typeL * 0.3, smooth.desk);
      lShZ = lerp(lShZ, -0.06, smooth.desk);
      lElX = lerp(lElX, -0.82 + typeL, smooth.desk);
      rShX = lerp(rShX, -0.72 + typeR * 0.3, smooth.desk);
      rShZ = lerp(rShZ, 0.06, smooth.desk);
      rElX = lerp(rElX, -0.82 + typeR, smooth.desk);
    }
    if (smooth.wave > 0.02 && smooth.desk < 0.3) {
      var waveSwing = Math.sin(elapsed * 8.5) * 0.35;
      rShX = lerp(rShX, -0.45, smooth.wave);
      rShZ = lerp(rShZ, 1.35 + waveSwing * 0.4, smooth.wave);
      rElX = lerp(rElX, -0.95 + waveSwing, smooth.wave);
    }

    leftArm.shoulder.rotation.set(lShX, 0, lShZ);
    leftArm.elbow.rotation.set(lElX, 0, 0);
    rightArm.shoulder.rotation.set(rShX, 0, rShZ);
    rightArm.elbow.rotation.set(rElX, 0, 0);

    // Desk & Laptop visibility + screen texture updates
    deskGroup.visible = smooth.desk > 0.02;
    if (deskGroup.visible) {
      deskGroup.scale.setScalar(0.55 + 0.45 * smooth.desk);
      deskGroup.position.y = -0.18 + 0.16 * smooth.desk;
      screenLight.intensity = smooth.desk * (isSearching ? 1.55 : 1.15);
      if (now - lastCanvasDrawMs > 95) {
        lastCanvasDrawMs = now;
        redrawLaptopScreen(elapsed);
      }
    } else {
      screenLight.intensity = 0;
    }

    // Search hologram visibility
    holoGroup.visible = smooth.globe > 0.03;
    if (holoGroup.visible) {
      holoGroup.scale.setScalar(smooth.globe);
      holoGlobe.rotation.y += dt * 1.4;
      holoGlobe.rotation.x = Math.sin(elapsed * 1.2) * 0.25;
      orbitRing1.rotation.z += dt * 2.1;
    }

    // Halo animation
    var haloScale = 1 + (isSpeaking ? smooth.level * 0.16 : isListening ? smooth.mic * 0.18 : 0);
    haloGroup.scale.setScalar(haloScale);
    haloArc.rotation.z += dt * (isLaptop ? 2.4 : isSpeaking || isListening ? 1.2 : 0.35);
    haloRingMat.opacity = isSpeaking || isListening ? 0.55 : isLaptop ? 0.45 : 0.24;

    renderer.render(scene, camera);
    rafId = requestAnimationFrame(animate);
  }

  document.addEventListener("visibilitychange", function () {
    if (!document.hidden && !state.paused && !rafId) {
      lastFrameMs = performance.now();
      rafId = requestAnimationFrame(animate);
    }
  });

  window.jarvis3d = {
    update: function (next) {
      if (!next || typeof next !== "object") return;
      var prevTheme = state.theme;
      for (var k in next) {
        if (Object.prototype.hasOwnProperty.call(next, k)) state[k] = next[k];
      }
      if (state.theme !== prevTheme) applyThemeColors();
      if (!state.paused && !document.hidden && !rafId) {
        lastFrameMs = performance.now();
        rafId = requestAnimationFrame(animate);
      }
    }
  };

  redrawLaptopScreen(0);
  lastFrameMs = performance.now();
  rafId = requestAnimationFrame(animate);
})();
