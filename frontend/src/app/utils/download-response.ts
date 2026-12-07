import { HttpResponse } from '@angular/common/http';

export function attachmentFilename(header: string | null, fallback: string): string {
  if (!header) return fallback;
  const extended = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(header)?.[1]?.trim();
  const quoted = /filename\s*=\s*"([^"]+)"/i.exec(header)?.[1];
  const plain = /filename\s*=\s*([^;]+)/i.exec(header)?.[1]?.trim();
  let name = fallback;
  try {
    name = extended ? decodeURIComponent(extended.replace(/^"|"$/g, '')) : quoted ?? plain ?? fallback;
  } catch {
    name = quoted ?? plain ?? fallback;
  }
  const safeName = name.split(/[\\/]/).pop()?.replace(/[\r\n\0]/g, '').trim();
  return safeName && safeName !== '.' && safeName !== '..' ? safeName : fallback;
}

export function downloadResponse(response: HttpResponse<Blob>, fallback: string): boolean {
  if (!response.body) return false;
  const url = URL.createObjectURL(response.body);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = attachmentFilename(response.headers.get('Content-Disposition'), fallback);
  anchor.click();
  setTimeout(() => URL.revokeObjectURL(url), 0);
  return true;
}
