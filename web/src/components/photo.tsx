/** Закрытое фото отдаёт api по cookie, поэтому next/image здесь не подходит. */
export function Photo({ src, name, large = false }: { src: string | null; name: string; large?: boolean }) {
  const size = large ? "size-28 text-4xl" : "size-14 text-xl";
  if (!src) {
    return (
      <span
        aria-hidden
        className={`flex shrink-0 items-center justify-center rounded-full bg-sun font-bold ${size}`}
      >
        {[...name][0]}
      </span>
    );
  }
  // eslint-disable-next-line @next/next/no-img-element
  return <img src={src} alt="" className={`shrink-0 rounded-full object-cover ${size}`} />;
}

/** photoId в адресе меняется вместе с фото, поэтому браузер не покажет старое. */
export function photoUrl(userId: string, photoId: string | null): string | null {
  return photoId && `/api/v1/alumni/${userId}/photo?v=${photoId}`;
}
