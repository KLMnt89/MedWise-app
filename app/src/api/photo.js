/** Web: the picked file itself, or its bytes when the browser only gave a URL. */
export async function photoPart(image) {
  return image.file || (await (await fetch(image.uri)).blob());
}
