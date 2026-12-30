> **Older background document.** Kept for its reasoning, price sweeps and source links. Where it disagrees with [HANDOVER.md](HANDOVER.md), the handover wins.

# Pocket Observatory: Monocular Plan (v1)

Goal: put a 50 mm monocular in front of the iPhone 16 Pro Max camera to gather far more light.
Status: plan and price sweep only. Written 2026-12-29. Companion to smart-telescope-plan.md and pocket-observatory-mount-plan.md.

## 1. The idea in numbers

The phone looks into the monocular's eyepiece (afocal coupling). The effective aperture is the smaller of the front lens and magnification x the phone lens opening (3.8 mm main, 5.6 mm 5x). All figures below are my calculations, before optical losses.

| Setup | Effective aperture | Effective focal length | Image scale | Use |
|---|---|---|---|---|
| Bare main camera | 3.8 mm | 6.8 mm | 73 arcsec/px binned | Milky Way, wide fields |
| Bare 5x | 5.6 mm | 15.7 mm | 15 arcsec/px | Large nebulae |
| 12x50 + main camera | ~46 mm | ~82 mm | ~6 arcsec/px binned, ~3 at 48 MP | Default deep-sky setup |
| 12x50 + 5x | 50 mm | ~188 mm | ~1.2 arcsec/px | Moon, small bright targets |

For comparison, a Seestar S30 Pro is 30 mm at about 3.7 arcsec/px and an S50 Pro is 50 mm at about 2.3.

### With the OnePlus 12R (the chosen camera)

The 12R's main lens opening is about 3.2 mm (my calculation from f/1.8 and a 24 mm equivalent lens on a 1/1.56 inch sensor), so the phone passes less of the monocular's light than the iPhone would.

| Monocular | Effective aperture | Effective focal length | Image scale (binned / full) | Closest Seestar by light |
|---|---|---|---|---|
| 12x50 as labelled | ~38 mm | ~68 mm | ~6 / ~3 arcsec/px | Between S30 (30 mm) and S50 (50 mm): about 1.6x an S30 |
| If really 8x33 | ~25 mm | ~45 mm | ~9 / ~4.5 arcsec/px | About 0.7x an S30 |
| True 16x50 | 50 mm | ~91 mm | ~4.5 / ~2.3 arcsec/px | S50 class on paper |

After light lost in budget glass, the 12x50 lands at roughly S30 level. The 12R needs 16x or more to use a full 50 mm front lens, so a higher-magnification optic suits it better than it suits the iPhone, at the cost of a narrower field. With 30 s exposures on a tracking mount, the exposure handicap against a Seestar disappears; sharpness remains the gap.

What changes and what does not:

- Stars get roughly 100 times more light than with the bare main camera (144 times by area, less losses in the glass).
- Nebulae and galaxies do not get brighter per pixel. They get 12 times bigger, so there are far more pixels on the object and far finer detail.
- The view through the main camera will be a round image about 5 to 6 degrees across in the middle of the frame, not a full frame. To be measured.

## 2. What to buy

Checklist:

- True 50 mm front lens, 10x to 12x. Below 13x the main camera cannot use the full 50 mm; 12x gives about 46 mm, which is close enough and keeps the system fast.
- BaK-4 prism, fully multi-coated lenses.
- A 1/4 inch tripod thread on the body. The mount will hold the monocular by this.
- Twist-up eyecup and long eye relief (15 mm or more), so the phone lens can sit at the right distance.
- 450 g or less.
- Avoid inflated labels such as 40x60, 80x100 or "300x zoom". Those numbers are not real.

### Price sweep, India (seen 2026-12-29; check live prices)

| Option | Where | Price | Notes |
|---|---|---|---|
| Cezo 12x50 monocular | Amazon.in | Rs 1,999 | Budget brand |
| Cason 12x50 monocular, BAK4, FMC | Amazon.in | Rs 2,399 | Includes phone adapter, small tripod, bag |
| K&F Concept 12x50 HD, BAK4, FMC | Amazon.in | Price not captured | Known photo-accessory brand; includes phone holder and tripod |
| Gosky Titan 12x50 | Desertcart India (import) | about Rs 11,640 | About USD 70 in the US |
| Unbranded 12x50, BAK4 | Amazon.in (import listing) | Rs 13,410 | No advantage visible over the above |
| Celestron Cavalry 8x42 | Amazon.in | about Rs 12,000 | Only 42 mm and 8x: about 30 mm effective |
| Bushnell Legend Ultra HD 10x42 | Amazon.in | Rs 25,500 | Excellent glass, but 42 mm and expensive |

Binoculars as a fallback (use one half; heavier, about 800 g):

| Option | Price |
|---|---|
| Celestron UpClose G2 10x50 | Rs 4,250 |
| Bushnell Falcon 10x50 | Rs 5,878 |
| Pentax Jupiter 12x50 | Rs 7,199 |

Not found on Amazon.in in this sweep: Celestron Outland X 10x50 monocular (about USD 80 to 95 abroad, includes a phone adapter and a 1/4 inch thread).

### Recommendation

Start with the Cason 12x50 at Rs 2,399. It is a cheap experiment and comes with a phone clip that is good enough for first tests. At this price the real aperture and sharpness may fall short of the label, so test it on arrival and return it if it fails:

1. Aperture: in a dark room shine a torch into the eyepiece and catch the beam leaving the front on paper held against the lens. The bright disc should be close to 50 mm. Under 40 mm, return it.
2. Exit pupil: hold it at arm's length pointed at a bright wall. The bright circle in the eyepiece should be about 4 mm (50 / 12).
3. Sharpness: look at a distant streetlight or bright star. A tight point with little colour fringing is a pass.

If it fails, step up to the K&F Concept or an imported Gosky Titan.

## 3. What it costs elsewhere in the project

- Drift: at about 6 arcsec per pixel a star crosses 2.4 pixels per second, against under 1 with the bare 5x. Untracked exposures must drop to 0.25 to 0.5 s, or the mount must track smoothly (Stage B).
- Weight: monocular plus phone plus adapter is about 0.75 kg, three times the bare phone. The v0.1 cradle and its small tilt motor will not carry it.
- Plate solving: a 5 degree field holds few bright stars. The app needs a deeper star catalogue (to about magnitude 10).
- Vignetting: the image is a bright circle that fades at the edge. Flat-field correction becomes necessary.
- Alignment: the phone lens must sit on the eyepiece axis to within a fraction of a millimetre and at the right distance.

## 4. Steps

| Step | What | Needs |
|---|---|---|
| MN0 | Buy, run the three arrival tests, photograph the Moon with the bundled clip and the stock camera at 1x | Monocular only |
| MN1 | Measure with the Phase 0 probe app: image circle size, vignetting, true image scale, best focus routine | App Phase 0 |
| MN2 | Print the light-tight coupler (section 4a), a 50 mm focusing mask and a dew shield | Monocular in hand and measured |
| MN3 | Mount: an optics saddle replaces the phone cradle. Monocular bolted by its 1/4 inch thread to a sliding balance rail; phone hangs on the eyepiece adapter. Stronger tilt drive | Mount v0.1 experience |
| MN4 | App: lens lock, short exposures, circular mask, flat-field, deeper catalogue, automatic scale calibration | App Phases 2 and 3 |
| MN5 | Smooth tracking (mount Stage B) for full 1 s exposures | MN3 |

MN0 can happen now. The rest follows the app.

## 4a. The coupler: sturdy and light-tight

Three printed pieces in black PETG, designed once the monocular is in hand.

- **Phone cap.** Slips over the top 70 mm or so of the phone and registers against its top edge and both sides, so the lens lands in the same place every time. The back wall has a pocket for the camera bump and one hole, over the main lens only. The other lenses stay covered, which also blocks stray light.
- **Eyepiece collar.** A split ring about 20 mm long that clamps round the monocular's eyecup with one M4 pinch screw.
- **Sliding joint.** A snout on the collar slides inside a socket on the cap, overlapping by 10 mm or more. Slide it to set the lens-to-eyepiece distance, then lock it with three M4 screws. Set once, then rigid.

Light-tightness comes from the overlap of the sliding joint, a foam ring pressed between the cap and the phone around the lens hole, and black felt lining the collar and the inside of the tube. Bare printed plastic is shiny, so every inside surface gets felt or matt black paint.

Sturdiness: the monocular is the backbone. It bolts to the mount by its 1/4 inch thread and the phone hangs from the eyepiece through the coupler; the phone never carries the monocular. A twist-up eyecup can have some play, so the mount saddle (MN3) adds a strut to the phone cap.

Dimensions:

- Phone side: Apple publishes exact camera positions for accessory makers; the cap is drawn from those for a bare phone. If the phone stays in a case, the case must be measured instead: outer width, thickness, and the camera cutout.
- Monocular side, to measure with calipers or a ruler when it arrives: eyecup outer diameter (twisted in and out), eyecup length, and eye relief (hold paper behind the eyepiece while pointing at a bright sky; the distance at which the bright circle is smallest and sharpest).

Until then, the phone clip bundled with the monocular plus a dark cloth over the joint is enough for the MN0 tests.

## 4b. Light-pollution filters, optical and software

Optical (later, optional):

- What a Seestar has: a built-in dual-band filter passing oxygen (OIII, 30 nm wide) and hydrogen (H-alpha, 20 nm wide).
- Equivalent to buy: a dual-band filter such as the SVBONY SV220 (7 nm bands). The 2 inch size is about USD 117 to 140 abroad and was listed on Amazon.in between about Rs 11,600 and Rs 23,300 (import); the 1.25 inch size is about USD 85 to 90.
- Where it goes: in front of the monocular's front lens, in a printed holder that doubles as the dew shield. Not between eyepiece and phone: light there arrives at steep angles, which shifts a narrow filter off its wavelengths (my reasoning from how these filters work). A 2 inch filter (about 45 mm clear) loses nothing with the 12R, which uses only 38 mm of the front lens. A 1.25 inch filter there would cut the aperture to about 26 mm.
- What it helps: emission nebulae (Orion, Lagoon, Carina, Rosette) from a city. It does not help galaxies, star clusters or the Pleiades.
- Caveats: phone cameras have a built-in filter that cuts deep red, so the hydrogen band is expected to come through weak (to be tested); a narrow filter leaves so little sky light that long exposures on a tracking mount become necessary.
- Order: not before the monocular and the mount have proved themselves. The filter costs five to ten times the monocular.

Software (part of the app from the start):

- Background and gradient removal, colour calibration, noise reduction, sharpening, rejection of satellites and aircraft, frame weighting.
- With a dual-band filter fitted: split the red channel (hydrogen) from green and blue (oxygen) for a two-colour nebula image.
- Limit: software can subtract the sky's glow but not the noise that glow adds. Only an optical filter, a darker site or more total time reduces that.

## 5. What to expect

On paper this is Seestar S30-class aperture and image scale. In practice a budget monocular will show soft stars toward the edge of the circle, colour fringes on bright stars, and some light loss in the prism and coatings. Real resolution is more likely around 10 arcsec than 3.

Good targets: the Moon (should be excellent), Orion Nebula, Pleiades, Andromeda's core, globular clusters, Jupiter's moons, Saturn as an oval.

### Target list for Amrabad (Bortle 2.5 to 3, about 16 degrees north)

My estimates, assuming an honest 12x50 on the 12R (about 38 mm, 6 arcsec per pixel, a round field about 5 degrees across), smooth tracking with 10 to 30 s frames, and 1 to 2 hours per target. With only the Stage A head, frames stay under half a second and only the first group is realistic.

Should look good:

- Orion Nebula with its wings; Pleiades with a trace of blue haze; Andromeda Galaxy filling the field with its two companions.
- Lagoon and Trifid together in one frame; Omega Centauri as a grainy ball of stars; M13.
- Open clusters: Double Cluster, Beehive, M7, M6, Wild Duck.
- Milky Way star clouds and dark lanes in Sagittarius and Scorpius.
- Carina Nebula, low in the south (about 14 degrees up at best).
- The Moon, Jupiter's moons, bright comets.

Recognisable but small or faint:

- Galaxies: M81 and M82 as a pair, M33, the Sculptor Galaxy, Centaurus A (its dark lane is marginal), M51 as two joined blobs, M83, the Leo Triplet as three smudges.
- Nebulae: Flame, Dumbbell (small teal shape), Helix (faint ring), Veil (marginal), Rosette and North America (faint, see the red caveat).
- Ring Nebula as a dot about 14 pixels across.

Out of reach:

- The Horsehead, the California and Heart nebulae, and other faint red hydrogen clouds: phone cameras cut deep red.
- Spiral detail in small galaxies, detail on planets, small planetary nebulae.
- The Magellanic Clouds: at or below the horizon from this latitude.

Faintest stars: roughly magnitude 13 (uncertain).

Season: January evenings favour Orion, Pleiades, Andromeda, Rosette, Double Cluster and Beehive. Carina and Omega Centauri rise before dawn and move into the evening by March and April. Sagittarius and Scorpius are best from March to May before the monsoon.

## 6. Risks

1. The budget optic may not be a true 50 mm. The arrival tests catch this.
2. The stock camera app can switch lenses by itself in the dark. Our app locks the lens; for MN0 use a bright target.
3. Balance and weight on the mount (MN3).
4. Dew on the front lens on humid nights.

## Sources

- Amazon.in monoculars Rs 1,900 to 3,000: https://www.amazon.in/Monoculars-%E2%82%B91-900-%E2%82%B93-000/s?rh=n%3A1389165031%2Cp_36%3A190000-300000
- Amazon.in monocular category: https://www.amazon.in/Monoculars-Binoculars-Telescopes-Optics/s?rh=n%3A1389165031&hidden-keywords=mobile+holders
- Gosky Titan, Desertcart India: https://www.desertcart.in/products/467725293-gosky-titan-12-x-50-monocular-telescope-high-power-with-smartphone-holder-tripod-ipx-7-waterproof-bak-4-prism-fmc-lens-monocular-for-adults-for-bird-watching-1250-hd
- Celestron Outland X 10x50 monocular specs: https://www.celestron.com/products/outland-x-10x50mm-monocular-with-smartphone-adapter
- Binocular prices, India: https://www.smartprix.com/binoculars/price-below_7000 and https://www.amazon.in/Binoculars-%E2%82%B93-900-%E2%82%B96-400/s?rh=n%3A1389160031%2Cp_36%3A390000-640000
