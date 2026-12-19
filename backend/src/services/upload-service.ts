import crypto from 'node:crypto';
import fs from 'node:fs/promises';
import path from 'node:path';
import type { MultipartFile } from '@fastify/multipart';

type ImageExtension = 'png' | 'jpg' | 'webp';

function detectImageType(buffer: Buffer): ImageExtension | null {
  if (buffer.length < 12) return null;

  // PNG magic bytes: 89 50 4E 47 0D 0A 1A 0A
  if (
    buffer[0] === 0x89 &&
    buffer[1] === 0x50 &&
    buffer[2] === 0x4e &&
    buffer[3] === 0x47 &&
    buffer[4] === 0x0d &&
    buffer[5] === 0x0a &&
    buffer[6] === 0x1a &&
    buffer[7] === 0x0a
  ) {
    return 'png';
  }

  // JPEG magic bytes: FF D8 FF
  if (buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) {
    return 'jpg';
  }

  // WebP magic bytes: RIFF....WEBP
  if (
    buffer.subarray(0, 4).toString('ascii') === 'RIFF' &&
    buffer.subarray(8, 12).toString('ascii') === 'WEBP'
  ) {
    return 'webp';
  }

  return null;
}

export async function saveAvatarUpload(
  file: MultipartFile,
  uploadDir: string,
  maxSizeMb: number,
): Promise<string> {
  return saveImageUpload(file, uploadDir, maxSizeMb, 'avatars');
}

export async function saveImageUpload(
  file: MultipartFile,
  uploadDir: string,
  maxSizeMb: number,
  folder: 'avatars' | 'photos',
): Promise<string> {
  const maxBytes = Math.round(maxSizeMb * 1024 * 1024);
  const buffer = await file.toBuffer();

  if (buffer.length === 0) {
    throw new Error('Uploaded file is empty');
  }
  if (buffer.length > maxBytes) {
    throw new Error(`Image exceeds maximum size of ${maxSizeMb} MB`);
  }

  const ext = detectImageType(buffer);
  if (!ext) {
    throw new Error('Only PNG, JPEG, and WebP images are allowed');
  }

  const avatarsDir = path.join(uploadDir, folder);
  await fs.mkdir(avatarsDir, { recursive: true });

  const filename = `${crypto.randomUUID()}.${ext}`;
  const fullPath = path.join(avatarsDir, filename);
  await fs.writeFile(fullPath, buffer);

  return `/uploads/${folder}/${filename}`;
}
