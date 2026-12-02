import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import type { HtmlTagDescriptor, Plugin } from 'vite';

function readPackageVersion(): string {
  try {
    const raw = readFileSync(resolve(process.cwd(), 'package.json'), 'utf8');
    const parsed = JSON.parse(raw) as { version?: string };
    return parsed.version ?? 'dev';
  } catch {
    return process.env.npm_package_version ?? 'dev';
  }
}

export interface SeoRouteConfig {
  path: string;
  canonicalUrl: string;
  ogType: 'website' | 'article';
  title: string;
  description: string;
  alternates: { hreflang: 'en' | 'ca' | 'x-default'; href: string }[];
  jsonLd: Record<string, unknown>[];
}

export function normalizePublicSiteUrl(raw?: string): string {
  const trimmed = raw?.trim();
  const candidate = trimmed && trimmed.length > 0 ? trimmed : 'http://localhost:5173';
  let parsed: URL;
  try {
    parsed = new URL(candidate);
  } catch {
    throw new Error(`Invalid VITE_PUBLIC_SITE_URL: "${candidate}"`);
  }
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    throw new Error(`VITE_PUBLIC_SITE_URL must use http or https protocol, got "${parsed.protocol}"`);
  }
  return parsed.origin;
}

export function parseNoIndex(raw?: string): boolean {
  const normalized = raw?.trim().toLowerCase();
  return normalized === 'true' || normalized === '1';
}

export function serializeJsonLd(data: unknown): string {
  return JSON.stringify(data).replace(/</g, '\\u003c');
}

export function buildRobotsTxt(siteUrl: string, noIndex: boolean): string {
  if (noIndex) {
    return ['User-agent: *', 'Disallow: /', ''].join('\n');
  }
  return ['User-agent: *', 'Allow: /', '', `Sitemap: ${siteUrl}/sitemap.xml`, ''].join('\n');
}

export function buildSitemapXml(siteUrl: string, noIndex: boolean): string {
  if (noIndex) {
    return [
      '<?xml version="1.0" encoding="UTF-8"?>',
      '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">',
      '</urlset>',
      '',
    ].join('\n');
  }

  const urls = [
    { loc: `${siteUrl}/`, changefreq: 'weekly', priority: '1.0' },
    { loc: `${siteUrl}/ca/`, changefreq: 'weekly', priority: '0.9' },
    { loc: `${siteUrl}/how-to-export-imdb-watchlist`, changefreq: 'monthly', priority: '0.8' },
    { loc: `${siteUrl}/ca/how-to-export-imdb-watchlist`, changefreq: 'monthly', priority: '0.8' },
    { loc: `${siteUrl}/help`, changefreq: 'monthly', priority: '0.8' },
    { loc: `${siteUrl}/ca/help`, changefreq: 'monthly', priority: '0.8' },
  ];

  const entries = urls
    .map(
      (u) =>
        `  <url>\n    <loc>${u.loc}</loc>\n    <changefreq>${u.changefreq}</changefreq>\n    <priority>${u.priority}</priority>\n  </url>`,
    )
    .join('\n');

  return [
    '<?xml version="1.0" encoding="UTF-8"?>',
    '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">',
    entries,
    '</urlset>',
    '',
  ].join('\n');
}

export function getRouteSeoConfig(filename: string, siteUrl: string): SeoRouteConfig {
  const normalizedPath = filename.replace(/\\/g, '/');
  const isCatalan = normalizedPath.includes('/ca/');

  if (normalizedPath.includes('how-to-export-imdb-watchlist')) {
    const enUrl = `${siteUrl}/how-to-export-imdb-watchlist`;
    const caUrl = `${siteUrl}/ca/how-to-export-imdb-watchlist`;
    const alternates: SeoRouteConfig['alternates'] = [
      { hreflang: 'en', href: enUrl },
      { hreflang: 'ca', href: caUrl },
      { hreflang: 'x-default', href: enUrl },
    ];
    if (isCatalan) {
      return {
        path: '/ca/how-to-export-imdb-watchlist',
        canonicalUrl: caUrl,
        ogType: 'article',
        title: "Com exportar la teva llista d'IMDb (CSV) i triar pel·lícula | And... Rolling!",
        description:
          "Guia pas a pas per exportar la teva llista d'IMDb com a fitxer CSV i fer-la girar a And... Rolling! (AndRolling), el selector de pel·lícules i sèries.",
        alternates,
        jsonLd: [
          {
            '@context': 'https://schema.org',
            '@type': 'HowTo',
            inLanguage: 'ca',
            name: "Com exportar la teva llista d'IMDb com a fitxer CSV",
            description:
              "Exporta la teva llista d'IMDb a CSV en menys d'un minut i importa-la a And... Rolling! per filtrar i triar una pel·lícula a l'atzar.",
            totalTime: 'PT2M',
          },
        ],
      };
    }
    const canonicalUrl = enUrl;
    return {
      path: '/how-to-export-imdb-watchlist',
      canonicalUrl,
      ogType: 'article',
      title: 'How to Export Your IMDb Watchlist (CSV) & Pick a Movie | And... Rolling!',
      description:
        'Step-by-step guide to exporting your IMDb watchlist as a CSV file and spinning it in And... Rolling! (AndRolling), the movie and TV watchlist picker.',
      alternates,
      jsonLd: [
        {
          '@context': 'https://schema.org',
          '@type': 'HowTo',
          name: 'How to Export Your IMDb Watchlist as a CSV File',
          description:
            'Export your IMDb watchlist to CSV in under a minute and import it into And... Rolling! to filter and spin a random movie pick.',
          totalTime: 'PT2M',
          step: [
            {
              '@type': 'HowToStep',
              position: 1,
              name: 'Open your IMDb Watchlist',
              text: 'Sign in to IMDb in a desktop or mobile browser and open Your Watchlist from your profile menu.',
            },
            {
              '@type': 'HowToStep',
              position: 2,
              name: 'Export the watchlist to CSV',
              text: 'Open the three-dot menu (or Export link at the bottom of your watchlist) and select Export to download your watchlist.csv file.',
            },
            {
              '@type': 'HowToStep',
              position: 3,
              name: 'Import into And... Rolling! & Spin',
              text: 'Open And... Rolling!, create a free account or sign in, upload your CSV file, filter by genre, rating, or runtime, and spin the 35mm reel.',
            },
          ],
        },
        {
          '@context': 'https://schema.org',
          '@type': 'FAQPage',
          mainEntity: [
            {
              '@type': 'Question',
              name: 'Can I try And... Rolling! without exporting my IMDb watchlist first?',
              acceptedAnswer: {
                '@type': 'Answer',
                text: 'Yes! Click Enter as Guest on the home page to browse and spin our official watchlists and public lists from other users with no signup required.',
              },
            },
            {
              '@type': 'Question',
              name: 'Is my IMDb watchlist CSV private?',
              acceptedAnswer: {
                '@type': 'Answer',
                text: 'Yes. Uploaded watchlists are private to your account by default, and you can also export a filtered slice back to CSV anytime.',
              },
            },
          ],
        },
      ],
    };
  }

  if (normalizedPath.includes('/help/') || normalizedPath.endsWith('/help/index.html')) {
    const enUrl = `${siteUrl}/help`;
    const caUrl = `${siteUrl}/ca/help`;
    const alternates: SeoRouteConfig['alternates'] = [
      { hreflang: 'en', href: enUrl },
      { hreflang: 'ca', href: caUrl },
      { hreflang: 'x-default', href: enUrl },
    ];
    if (isCatalan) {
      return {
        path: '/ca/help',
        canonicalUrl: caUrl,
        ogType: 'article',
        title: "Ajuda, guia d'ús i preguntes freqüents | And... Rolling!",
        description:
          "Ajuda, guia d'ús, xuleta del constructor de consultes, resolució de problemes amb CSV d'IMDb i preguntes freqüents per a And... Rolling! (AndRolling).",
        alternates,
        jsonLd: [
          {
            '@context': 'https://schema.org',
            '@type': 'FAQPage',
            inLanguage: 'ca',
            mainEntity: [
              {
                '@type': 'Question',
                name: 'Les meves llistes importades són privades?',
                acceptedAnswer: {
                  '@type': 'Answer',
                  text: 'Sí. Les llistes que puges són privades per al teu compte per defecte. Només les llistes marcades explícitament com a públiques o oficials apareixen al mode convidat.',
                },
              },
              {
                '@type': 'Question',
                name: 'Com funcionen Només no vistos i el recordatori d’última sessió?',
                acceptedAnswer: {
                  '@type': 'Answer',
                  text: 'Activa Només no vistos per excloure títols que ja has vist abans de girar el rodet. L’últim títol seleccionat es recorda perquè el puguis marcar com a vist en un clic a la següent visita.',
                },
              },
              {
                '@type': 'Question',
                name: 'No trobo el botó d’exportació a IMDb. Què faig?',
                acceptedAnswer: {
                  '@type': 'Answer',
                  text: 'L’aplicació mòbil d’IMDb amaga l’exportació CSV. Obre la teva llista des d’un navegador web i selecciona Export al menú de tres punts.',
                },
              },
            ],
          },
        ],
      };
    }
    return {
      path: '/help',
      canonicalUrl: enUrl,
      ogType: 'article',
      title: 'Help, usage and FAQ | And... Rolling!',
      description:
        'Help, usage guide, Query Constructor cheat sheet, IMDb CSV troubleshooting, and FAQs for And... Rolling! (AndRolling).',
      alternates,
      jsonLd: [
        {
          '@context': 'https://schema.org',
          '@type': 'FAQPage',
          inLanguage: 'en',
          mainEntity: [
            {
              '@type': 'Question',
              name: 'Are my uploaded watchlists private?',
              acceptedAnswer: {
                '@type': 'Answer',
                text: 'Yes. Watchlists you import are private to your account by default. Only lists explicitly marked public or official appear in Guest Mode.',
              },
            },
            {
              '@type': 'Question',
              name: 'How do Unseen Only and the last-session prompt work?',
              acceptedAnswer: {
                '@type': 'Answer',
                text: 'Toggle Unseen Only to exclude titles you have already watched before spinning. Your last picked film is remembered so you can mark it as seen in one click on your next visit.',
              },
            },
            {
              '@type': 'Question',
              name: 'Cannot find the Export button on IMDb?',
              acceptedAnswer: {
                '@type': 'Answer',
                text: 'The IMDb mobile app hides CSV export. Open your watchlist in a desktop or mobile web browser instead and select Export from the three-dot menu.',
              },
            },
          ],
        },
      ],
    };
  }

  const enHome = `${siteUrl}/`;
  const caHome = `${siteUrl}/ca/`;
  const homeAlternates: SeoRouteConfig['alternates'] = [
    { hreflang: 'en', href: enHome },
    { hreflang: 'ca', href: caHome },
    { hreflang: 'x-default', href: enHome },
  ];

  if (isCatalan) {
    return {
      path: '/ca/',
      canonicalUrl: caHome,
      ogType: 'website',
      title: "And... Rolling! (AndRolling) | Selector de pel·lícules i sèries d'IMDb",
      description:
        "Deixa de fer scroll a la teva llista. Prova les nostres llistes oficials i llistes públiques d'altres usuaris en mode convidat o importa el teu CSV d'IMDb, filtra per gènere, puntuació o durada i fes girar el rodet de 35mm amb And... Rolling!.",
      alternates: homeAlternates,
      jsonLd: [],
    };
  }

  const canonicalUrl = enHome;
  return {
    path: '/',
    canonicalUrl,
    ogType: 'website',
    title: 'And... Rolling! (AndRolling) | Movie and TV Watchlist Picker',
    description:
      'Stop scrolling your watchlist. Try our official watchlists and public lists from other users in Guest Mode, or import your IMDb CSV, filter by mood, rating, or runtime, and spin the 35mm reel with And... Rolling!.',
    alternates: homeAlternates,
    jsonLd: [
      {
        '@context': 'https://schema.org',
        '@type': 'SoftwareApplication',
        name: 'And... Rolling!',
        alternateName: ['AndRolling', 'And...Rolling!'],
        applicationCategory: 'EntertainmentApplication',
        operatingSystem: 'Web',
        url: canonicalUrl,
        description:
          'Personal movie and TV watchlist manager and random picker with IMDb CSV import compatibility, mood filters, boolean Query Constructor, and 35mm filmstrip reel.',
        offers: {
          '@type': 'Offer',
          price: '0',
          priceCurrency: 'USD',
        },
      },
    ],
  };
}

export function buildSeoHeadTags(config: SeoRouteConfig, siteUrl: string, noIndex: boolean): HtmlTagDescriptor[] {
  const ogImageUrl = `${siteUrl}/og-image.png`;
  const robotsContent = noIndex ? 'noindex, nofollow' : 'index, follow';

  const tags: HtmlTagDescriptor[] = [
    { tag: 'meta', attrs: { name: 'robots', content: robotsContent }, injectTo: 'head' },
    { tag: 'link', attrs: { rel: 'canonical', href: config.canonicalUrl }, injectTo: 'head' },
    ...config.alternates.map((alt) => ({
      tag: 'link' as const,
      attrs: { rel: 'alternate', hreflang: alt.hreflang, href: alt.href },
      injectTo: 'head' as const,
    })),
    { tag: 'meta', attrs: { property: 'og:type', content: config.ogType }, injectTo: 'head' },
    { tag: 'meta', attrs: { property: 'og:site_name', content: 'And... Rolling!' }, injectTo: 'head' },
    { tag: 'meta', attrs: { property: 'og:title', content: config.title }, injectTo: 'head' },
    { tag: 'meta', attrs: { property: 'og:description', content: config.description }, injectTo: 'head' },
    { tag: 'meta', attrs: { property: 'og:url', content: config.canonicalUrl }, injectTo: 'head' },
    { tag: 'meta', attrs: { property: 'og:image', content: ogImageUrl }, injectTo: 'head' },
    { tag: 'meta', attrs: { property: 'og:image:width', content: '1200' }, injectTo: 'head' },
    { tag: 'meta', attrs: { property: 'og:image:height', content: '630' }, injectTo: 'head' },
    { tag: 'meta', attrs: { name: 'twitter:card', content: 'summary_large_image' }, injectTo: 'head' },
    { tag: 'meta', attrs: { name: 'twitter:title', content: config.title }, injectTo: 'head' },
    { tag: 'meta', attrs: { name: 'twitter:description', content: config.description }, injectTo: 'head' },
    { tag: 'meta', attrs: { name: 'twitter:image', content: ogImageUrl }, injectTo: 'head' },
  ];

  for (const schema of config.jsonLd) {
    tags.push({
      tag: 'script',
      attrs: { type: 'application/ld+json' },
      children: serializeJsonLd(schema),
      injectTo: 'head',
    });
  }

  return tags;
}

export function viteSeoPlugin(): Plugin {
  const siteUrl = normalizePublicSiteUrl(process.env.VITE_PUBLIC_SITE_URL);
  const noIndex = parseNoIndex(process.env.VITE_NOINDEX);

  return {
    name: 'androlling-seo-plugin',
    transformIndexHtml: {
      order: 'post',
      handler(html, ctx) {
        const config = getRouteSeoConfig(ctx.filename, siteUrl);
        return {
          html: html.replace(/<!--APP_VERSION-->/g, readPackageVersion()),
          tags: buildSeoHeadTags(config, siteUrl, noIndex),
        };
      },
    },
    generateBundle() {
      this.emitFile({
        type: 'asset',
        fileName: 'sitemap.xml',
        source: buildSitemapXml(siteUrl, noIndex),
      });
      this.emitFile({
        type: 'asset',
        fileName: 'robots.txt',
        source: buildRobotsTxt(siteUrl, noIndex),
      });
    },
  };
}
