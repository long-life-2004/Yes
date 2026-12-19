function escapeXml(str = '') {
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

export function generateSvgIcon({ appName = 'App', prompt = '', buildType = 'application', customLogoInstructions = '' }) {
  const combined = `${appName} ${prompt} ${customLogoInstructions}`.toLowerCase();
  const invert = combined.includes('black background') || combined.includes('dark logo bg');
  const bg = invert ? '#000000' : '#FFFFFF';
  const fg = invert ? '#FFFFFF' : '#000000';
  const safeName = escapeXml(appName);

  let motif;
  if (buildType === 'game' || /game|arcade|space|shooter|racing|jump|ball|brick|chess|puzzle|rpg/.test(combined)) {
    if (/space|rocket|star|alien|galaxy|shooter/.test(combined)) {
      motif = `
        <path d="M256 88 L322 250 L292 250 L292 332 L220 332 L220 250 L190 250 Z" fill="${fg}"/>
        <circle cx="256" cy="202" r="24" fill="${bg}"/>
        <path d="M180 280 L144 358 L220 332 Z" fill="${fg}"/>
        <path d="M332 280 L368 358 L292 332 Z" fill="${fg}"/>
        <path d="M228 352 L256 420 L284 352 Z" fill="${fg}"/>
      `;
    } else if (/ball|brick|bounce|pong|soccer|sport/.test(combined)) {
      motif = `
        <rect x="110" y="106" width="84" height="36" rx="8" fill="${fg}"/>
        <rect x="214" y="106" width="84" height="36" rx="8" fill="${fg}"/>
        <rect x="318" y="106" width="84" height="36" rx="8" fill="${fg}"/>
        <circle cx="256" cy="252" r="46" fill="${fg}"/>
        <rect x="136" y="366" width="240" height="36" rx="18" fill="${fg}"/>
      `;
    } else {
      motif = `
        <rect x="86" y="156" width="340" height="200" rx="82" fill="${fg}"/>
        <rect x="158" y="218" width="26" height="76" rx="8" fill="${bg}"/>
        <rect x="133" y="243" width="76" height="26" rx="8" fill="${bg}"/>
        <circle cx="330" cy="238" r="18" fill="${bg}"/>
        <circle cx="366" cy="274" r="18" fill="${bg}"/>
      `;
    }
  } else if (/chat|message|social|talk|mail/.test(combined)) {
    motif = `
      <rect x="96" y="118" width="320" height="224" rx="56" fill="${fg}"/>
      <path d="M188 338 L156 410 L264 338 Z" fill="${fg}"/>
      <circle cx="192" cy="230" r="20" fill="${bg}"/>
      <circle cx="256" cy="230" r="20" fill="${bg}"/>
      <circle cx="320" cy="230" r="20" fill="${bg}"/>
    `;
  } else if (/music|audio|sound|beat|radio|podcast/.test(combined)) {
    motif = `
      <rect x="120" y="206" width="40" height="100" rx="20" fill="${fg}"/>
      <rect x="184" y="138" width="40" height="236" rx="20" fill="${fg}"/>
      <rect x="248" y="176" width="40" height="160" rx="20" fill="${fg}"/>
      <rect x="312" y="116" width="40" height="280" rx="20" fill="${fg}"/>
      <rect x="376" y="220" width="28" height="72" rx="14" fill="${fg}"/>
    `;
  } else if (/wallet|bank|money|finance|expense|budget|pay|shop|store/.test(combined)) {
    motif = `
      <rect x="96" y="146" width="320" height="220" rx="34" fill="${fg}"/>
      <rect x="96" y="198" width="320" height="32" fill="${bg}"/>
      <rect x="140" y="278" width="96" height="28" rx="10" fill="${bg}"/>
      <circle cx="348" cy="292" r="22" fill="${bg}"/>
    `;
  } else if (/pan|fry|cook|food|recipe|kitchen/.test(combined)) {
    motif = `
      <path d="M336 196 L432 132 C446 122 464 134 456 150 L446 164 L356 226 Z" fill="${fg}"/>
      <ellipse cx="222" cy="272" rx="144" ry="116" transform="rotate(-14 222 272)" fill="${fg}"/>
      <ellipse cx="218" cy="256" rx="122" ry="94" transform="rotate(-14 218 256)" fill="${bg}"/>
      <path d="M182 224 L138 256 L182 288 L182 270 L160 256 L182 242 Z" fill="${fg}"/>
      <path d="M254 224 L298 256 L254 288 L254 270 L276 256 L254 242 Z" fill="${fg}"/>
      <path d="M232 200 L194 260 L220 260 L204 312 L246 248 L218 248 Z" fill="${fg}"/>
    `;
  } else if (/camera|photo|gallery|video|scan/.test(combined)) {
    motif = `
      <rect x="92" y="156" width="328" height="228" rx="40" fill="${fg}"/>
      <path d="M196 156 L218 118 L294 118 L316 156 Z" fill="${fg}"/>
      <circle cx="256" cy="270" r="68" fill="${bg}"/>
      <circle cx="256" cy="270" r="42" fill="${fg}"/>
      <circle cx="256" cy="270" r="18" fill="${bg}"/>
    `;
  } else if (/task|todo|note|plan|calendar|habit|clock|timer/.test(combined)) {
    motif = `
      <rect x="116" y="106" width="280" height="300" rx="42" fill="none" stroke="${fg}" stroke-width="28"/>
      <path d="M182 256 L232 308 L334 198" fill="none" stroke="${fg}" stroke-width="32" stroke-linecap="round" stroke-linejoin="round"/>
    `;
  } else if (/calc|math|convert|tool/.test(combined)) {
    motif = `
      <rect x="116" y="88" width="280" height="336" rx="40" fill="${fg}"/>
      <rect x="152" y="128" width="208" height="68" rx="16" fill="${bg}"/>
      <circle cx="184" cy="252" r="22" fill="${bg}"/>
      <circle cx="256" cy="252" r="22" fill="${bg}"/>
      <circle cx="328" cy="252" r="22" fill="${bg}"/>
      <circle cx="184" cy="324" r="22" fill="${bg}"/>
      <circle cx="256" cy="324" r="22" fill="${bg}"/>
      <rect x="306" y="302" width="44" height="72" rx="22" fill="${bg}"/>
    `;
  } else {
    const letter = escapeXml((appName.trim()[0] || 'A').toUpperCase());
    motif = `
      <rect x="92" y="92" width="328" height="328" rx="76" fill="${fg}"/>
      <text x="256" y="314" text-anchor="middle" font-family="Inter, Arial, sans-serif" font-weight="900" font-size="196" fill="${bg}">${letter}</text>
    `;
  }

  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512" role="img" aria-label="${safeName} App Icon">
  <rect width="512" height="512" rx="96" fill="${bg}"/>
  <rect x="12" y="12" width="488" height="488" rx="86" fill="none" stroke="${fg}" stroke-width="8"/>
  ${motif}
</svg>`;
}
