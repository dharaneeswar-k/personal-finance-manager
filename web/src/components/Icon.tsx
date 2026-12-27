const files = import.meta.glob<string>('../icons/*.svg', { query: '?raw', import: 'default', eager: true });
const svg = Object.fromEntries(
  Object.entries(files).map(([path, text]) => [path.slice(path.lastIndexOf('/') + 1, -4), text.replace('<svg ', '<svg aria-hidden="true" ')]),
);

/** Our own SVG files only. Line icons take the text colour. */
export function Icon({ name, size }: { name: string; size?: number }) {
  let text = svg[name] ?? svg.other!;
  if (size) text = text.replace(/width="\d+" height="\d+"/, `width="${size}" height="${size}"`);
  return <span className="icon" dangerouslySetInnerHTML={{ __html: text }} />;
}
