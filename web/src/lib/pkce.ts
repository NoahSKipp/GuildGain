function base64UrlEncode(bytes: Uint8Array): string {
  let binary = '';
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]!);
  }
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function randomBytes(length: number): Uint8Array {
  const out = new Uint8Array(length);
  if (window.crypto?.getRandomValues) {
    window.crypto.getRandomValues(out);
  } else {
    for (let i = 0; i < length; i++) {
      out[i] = Math.floor(Math.random() * 256);
    }
  }
  return out;
}

// Pure-TypeScript SHA-256 fallback so PKCE S256 works on plain HTTP LAN homelab URLs
// where window.crypto.subtle is unavailable.
function sha256Fallback(ascii: string): Uint8Array {
  const mathPow = Math.pow;
  const maxWord = mathPow(2, 32);
  let i = 0;
  let j = 0;
  const words: number[] = [];
  const asciiBitLength = ascii.length * 8;

  const hash: number[] = [];
  const k: number[] = [];
  let primeCounter = 0;

  const isComposite: Record<number, number> = {};
  for (let candidate = 2; primeCounter < 64; candidate++) {
    if (!isComposite[candidate]) {
      for (i = 0; i < 313; i += candidate) {
        isComposite[i] = candidate;
      }
      hash[primeCounter] = (mathPow(candidate, 0.5) * maxWord) | 0;
      k[primeCounter++] = (mathPow(candidate, 1 / 3) * maxWord) | 0;
    }
  }

  let padded = ascii + '\x80';
  while ((padded.length % 64) - 56) padded += '\x00';
  for (i = 0; i < padded.length; i++) {
    j = padded.charCodeAt(i);
    words[i >> 2] = (words[i >> 2] || 0) | (j << (((3 - i) % 4) * 8));
  }
  words[words.length] = (asciiBitLength / maxWord) | 0;
  words[words.length] = asciiBitLength;

  let h = hash.slice(0, 8);
  for (j = 0; j < words.length; ) {
    const w = words.slice(j, (j += 16));
    const oldHash = h.slice(0);
    for (i = 0; i < 64; i++) {
      const w15 = w[i - 15]!;
      const w2 = w[i - 2]!;
      const a = h[0]!;
      const e = h[4]!;
      const temp1 =
        (h[7]! +
          (rightRotate(e, 6) ^ rightRotate(e, 11) ^ rightRotate(e, 25)) +
          ((e & h[5]!) ^ (~e & h[6]!)) +
          k[i]! +
          (w[i] =
            i < 16
              ? w[i] || 0
              : ((w[i - 16] || 0) +
                  (rightRotate(w15, 7) ^ rightRotate(w15, 18) ^ (w15 >>> 3)) +
                  (w[i - 7] || 0) +
                  (rightRotate(w2, 17) ^ rightRotate(w2, 19) ^ (w2 >>> 10))) |
                0)) |
        0;
      const temp2 =
        ((rightRotate(a, 2) ^ rightRotate(a, 13) ^ rightRotate(a, 22)) +
          ((a & h[1]!) ^ (a & h[2]!) ^ (h[1]! & h[2]!))) |
        0;
      h = [(temp1 + temp2) | 0].concat(h.slice(0, 7));
      h[4] = (h[4]! + temp1) | 0;
    }
    for (i = 0; i < 8; i++) {
      h[i] = (h[i]! + oldHash[i]!) | 0;
    }
  }

  const out = new Uint8Array(32);
  for (i = 0; i < 8; i++) {
    const val = h[i]!;
    out[i * 4] = (val >>> 24) & 0xff;
    out[i * 4 + 1] = (val >>> 16) & 0xff;
    out[i * 4 + 2] = (val >>> 8) & 0xff;
    out[i * 4 + 3] = val & 0xff;
  }
  return out;
}

function rightRotate(value: number, amount: number): number {
  return (value >>> amount) | (value << (32 - amount));
}

export async function generatePkcePair(): Promise<{
  codeVerifier: string;
  codeChallenge: string;
  state: string;
}> {
  const codeVerifier = base64UrlEncode(randomBytes(32));
  const state = base64UrlEncode(randomBytes(16));

  let digest: Uint8Array;
  if (window.crypto?.subtle) {
    const data = new TextEncoder().encode(codeVerifier);
    const buffer = await window.crypto.subtle.digest('SHA-256', data);
    digest = new Uint8Array(buffer);
  } else {
    digest = sha256Fallback(codeVerifier);
  }

  return {
    codeVerifier,
    codeChallenge: base64UrlEncode(digest),
    state,
  };
}
