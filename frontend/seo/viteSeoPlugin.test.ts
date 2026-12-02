import { describe, expect, it } from 'vitest';
import {
  buildRobotsTxt,
  buildSeoHeadTags,
  buildSitemapXml,
  getRouteSeoConfig,
  normalizePublicSiteUrl,
  parseNoIndex,
  serializeJsonLd,
} from './viteSeoPlugin';

describe('viteSeoPlugin helpers', () => {
  it('normalizes valid http/https URLs to origin and rejects unsafe schemes', () => {
    expect(normalizePublicSiteUrl(undefined)).toBe('http://localhost:5173');
    expect(normalizePublicSiteUrl('  https://androlling.duckdns.org/some/path?x=1  ')).toBe(
      'https://androlling.duckdns.org',
    );
    expect(() => normalizePublicSiteUrl('javascript:alert(1)')).toThrow(/http or https/i);
    expect(() => normalizePublicSiteUrl('not-a-url')).toThrow(/Invalid VITE_PUBLIC_SITE_URL/);
  });

  it('parses VITE_NOINDEX flags safely', () => {
    expect(parseNoIndex(undefined)).toBe(false);
    expect(parseNoIndex('false')).toBe(false);
    expect(parseNoIndex('true')).toBe(true);
    expect(parseNoIndex('1')).toBe(true);
  });

  it('escapes < in JSON-LD serialization to prevent script breakout', () => {
    const serialized = serializeJsonLd({ name: '</script><script>alert(1)</script>' });
    expect(serialized).not.toContain('</script>');
    expect(serialized).toContain('\\u003c/script>');
  });

  it('generates indexable vs noindex robots.txt and sitemap.xml', () => {
    const prodRobots = buildRobotsTxt('https://androlling.example.com', false);
    expect(prodRobots).toContain('Allow: /');
    expect(prodRobots).toContain('Sitemap: https://androlling.example.com/sitemap.xml');

    const stagingRobots = buildRobotsTxt('https://staging.example.com', true);
    expect(stagingRobots).toContain('Disallow: /');
    expect(stagingRobots).not.toContain('Sitemap:');

    const prodSitemap = buildSitemapXml('https://androlling.example.com', false);
    expect(prodSitemap).toContain('<loc>https://androlling.example.com/</loc>');
    expect(prodSitemap).toContain(
      '<loc>https://androlling.example.com/how-to-export-imdb-watchlist</loc>',
    );
    expect(prodSitemap).toContain('<loc>https://androlling.example.com/help</loc>');
    expect(prodSitemap).toContain('<loc>https://androlling.example.com/ca/help</loc>');

    const stagingSitemap = buildSitemapXml('https://staging.example.com', true);
    expect(stagingSitemap).not.toContain('<loc>');
  });

  it('builds route-specific JSON-LD and meta tags for / and /how-to-export-imdb-watchlist', () => {
    const homeConfig = getRouteSeoConfig('/app/index.html', 'https://androlling.example.com');
    expect(homeConfig.canonicalUrl).toBe('https://androlling.example.com/');
    expect(homeConfig.jsonLd[0]).toMatchObject({
      '@type': 'SoftwareApplication',
      name: 'And... Rolling!',
      alternateName: ['AndRolling', 'And...Rolling!'],
    });

    const homeTags = buildSeoHeadTags(homeConfig, 'https://androlling.example.com', false);
    expect(homeTags).toContainEqual(
      expect.objectContaining({ tag: 'meta', attrs: { name: 'robots', content: 'index, follow' } }),
    );
    expect(homeTags).toContainEqual(
      expect.objectContaining({
        tag: 'link',
        attrs: { rel: 'canonical', href: 'https://androlling.example.com/' },
      }),
    );

    const guideConfig = getRouteSeoConfig(
      '/app/how-to-export-imdb-watchlist/index.html',
      'https://staging.example.com',
    );
    expect(guideConfig.canonicalUrl).toBe(
      'https://staging.example.com/how-to-export-imdb-watchlist',
    );
    expect(guideConfig.jsonLd.map((s) => s['@type'])).toEqual(['HowTo', 'FAQPage']);

    const stagingTags = buildSeoHeadTags(guideConfig, 'https://staging.example.com', true);
    expect(stagingTags).toContainEqual(
      expect.objectContaining({
        tag: 'meta',
        attrs: { name: 'robots', content: 'noindex, nofollow' },
      }),
    );

    const helpEnConfig = getRouteSeoConfig('/app/help/index.html', 'https://androlling.example.com');
    expect(helpEnConfig.canonicalUrl).toBe('https://androlling.example.com/help');
    expect(helpEnConfig.jsonLd.map((s) => s['@type'])).toEqual(['FAQPage']);
    expect(helpEnConfig.alternates).toContainEqual({
      hreflang: 'ca',
      href: 'https://androlling.example.com/ca/help',
    });

    const helpCaConfig = getRouteSeoConfig('/app/ca/help/index.html', 'https://androlling.example.com');
    expect(helpCaConfig.canonicalUrl).toBe('https://androlling.example.com/ca/help');
    expect(helpCaConfig.jsonLd[0]).toMatchObject({
      '@type': 'FAQPage',
      inLanguage: 'ca',
    });
  });
});
