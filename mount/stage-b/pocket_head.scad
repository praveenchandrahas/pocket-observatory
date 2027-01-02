// Pocket Observatory - Stage B alt-az head, draft v0.1 (checked on screen only, untested)
// Units: millimetres. OpenSCAD 2021 or later.
//
// Set `part` to one of the printed parts:
//   base | tripod_plate | turntable | pan_motor_mount | arm | drum | saddle |
//   rail_jaw | phone_strut | elec_tray | tilt_spacer | pan_spacer | coupon
// to get that part in its print orientation, or "assembly" to see it all.
// Check groups (assembly coordinates, used by check.py):
//   check_fixed | check_rot | check_tilt
part = "assembly";

alt        = 40;        // tilt shown: 0 = horizon, 90 = zenith
optic      = "tube";    // tube | cason | none
phone_pose = "landscape"; // landscape: long side parallel to the tilt axis; portrait: across it

$fn = 96;

// ================= conventions =================
// Assembly coordinates: origin on the pan axis at the top of the ball race (base top).
// z up. The tilt axis runs along x at height z_A. At alt = 0 the optic looks along +y.
// The arm stands on the -x side of the pan axis; the optic hangs on the +x side of it.
// Tilting parts are modelled in tilting coordinates (origin on the tilt axis, same x,
// optic along +y) and placed with translate([0, 0, z_A]) rotate([alt, 0, 0]).
// Numbers marked (est) are placeholders until the monocular, the phone in its case
// and the tripod top are measured.

// ---------- hardware ----------
m3 = 3.4;  m3_tap = 2.6;
m4 = 4.4;  m4_tap = 3.5;  m4_nut_af = 7.2;
m8 = 8.4;  m8_head_af = 13.3; m8_nyloc_h = 8;
b608_od = 22.15;    // 608 bearing seat (22 mm bearing + fit); tune with the coupon
b608_w  = 7;
qtr_nut_af = 11.4;  qtr_nut_h = 6.0;   // 1/4 inch-20 hex nut (7/16 in across flats)

// NEMA 17 motor (42HS40 class)
nema_w = 42.3; nema_len = 40; nema_pitch = 31; nema_boss = 22; nema_shaft = 24;

// GT2 belt and 16-tooth pulley
belt_t = 1.38; belt_w = 6;
pin_pitch_r = 16 * 2 / (2 * PI);   // 5.09
pul_flange_r = 6.5;                // pulley flange radius, for clearance
idler_r = 6.1; idler_flange_r = 9; idler_h = 8.5;   // GT2 smooth idler, 3 mm bore

// Smooth drum for the belt, teeth-in: belt pitch line sits about 1 mm outside the drum.
// 16:1 needs a pitch circle of 16 x 16 x 2 / pi = 163 mm (calc), so the drum is 161 mm.
drum_r = 80.5;
lip_r  = 82;

// ---------- pan: base, ball race, turntable ----------
ball_d   = 6;
race_r   = 60;
ball_gap = 2.5;
base_top_t = 8;
base_bot   = -30;          // underside of the base
tt_t   = 8;
tt_r   = 88;
z_tt   = ball_gap;         // turntable underside
z_T    = ball_gap + tt_t;  // turntable top (10.5)
belt_z0 = -9; belt_z1 = -3;  // pan belt band on the base

// kingpin stack (M8 x 35, head in the base, nyloc on top)
// M8 head sits in a pocket from the base underside (z -30) up to the floor
kp_floor_z = -24.5;               // underside of the floor the head bears on
kp_floor_top = -18;
kp_post_top  = -15.6;             // lower 608 inner ring sits here
lo_608_z = kp_post_top;           // lower bearing z -15.6 .. -8.6
pan_spacer_h = 2;
up_608_z = lo_608_z + b608_w + pan_spacer_h;   // upper bearing -6.6 .. 0.4
pan_float = 0.25;                 // turntable may rise or sink this much before the shoulder stops it
tt_boss_r  = 16;
tt_boss_z0 = -16;

// ---------- pan motor (rides on the turntable, shaft down) ----------
pm_ang   = 255;      // direction of the pan motor from the pan axis (clear of the optic's swing)
pm_r     = 99;       // pinion centre radius
pm_face  = 6;        // motor face height (floor of the mount is under it)
id_r     = 93;       // idler centre radius
id_ang   = 10;       // idlers at +/- this angle from the pinion
mount_u0 = 56;       // mount flange starts at this radius
notch_u0 = 73;       // turntable notch starts here

// ---------- arm and tilt axis ----------
H   = 197;           // tilt axis above the turntable top: set by the phone's swing (calc, est)
z_A = z_T + H;
xw  = -26;           // +x face of the arm web
web_t = 8;
arm_half_w = 29;     // half width of the arm (y)
fl_t  = 6;           // flange thickness
fl_depth = 50;       // flanges reach from the web's +x face to xw - fl_depth
boss_r = 17;
boss_len = 34;       // from the web's +x face to the far bearing seat end
foot_t = 8;
foot_x0 = xw - 58;
tm_c = 108;          // tilt pinion below the tilt axis
park_r = 60;         // parking pin radius on the drum
park_angles = [0, 45, 90];   // tilt angles with a parking hole

// ---------- drum, saddle, optic mount ----------
rim_in_r = 74;
drum_x0 = xw + 7.5;  // belt lip side (toward the arm)
belt_x0 = xw + 9;  belt_x1 = xw + 15;
dweb_x0 = xw + 17; dweb_x1 = xw + 20;
hub_r   = 25;
hub_x1  = dweb_x1;   // hub ends flush with the web face (print face)
ped_len = 12;        // saddle pedestal: finger room behind the rail for the 1/4 inch screw
sad_t   = 10;
sad_len = 200;
sad_h   = 60;
slot_w  = 6.8;       // 1/4 inch screw
sad_x0  = hub_x1 + ped_len;
sad_x1  = sad_x0 + sad_t;
clamp_angles = [0, -90];  // belt end slots: top and front of the drum at alt 0

// ---------- optic stand-ins (est) ----------
tube_d = 80;  tube_len = 430; tube_foot = 20;  // Travel Scope 70 class, foot height above the tube
tube_rear = 84;      // tube rear end behind the tilt axis at balance (calc from masses, est)
focuser_len = 40; focuser_d = 36;
phone_gap = 50;      // focuser end to the phone's back (eyepiece + coupler, est)
ph_l = 170; ph_w = 85; ph_t = 14;   // 12R in a thick case (est)
ph_lens_end = 25;   // lens centre from the camera end of the case (est)
ph_lens_edge = 25;  // lens centre from the nearer long edge (est)
cas_len = 180; cas_w = 65; cas_h = 80; cas_foot = 8;  // Cason 12x50 (listing 65x80x180, est)
cas_front = 120;     // Cason front end ahead of the tilt axis at balance (calc, est)
cas_phone_gap = 30;

tube_x = sad_x1 + tube_foot + tube_d / 2;
cas_x  = sad_x1 + cas_foot + cas_w / 2;

// ================= helpers =================
module polar(r, a) { rotate(a) translate([r, 0, 0]) children(); }
module hexagon(af, h) { cylinder(d = af / cos(30), h = h, $fn = 6); }
module ring(r0, r1, h) { difference() { cylinder(r = r1, h = h); translate([0, 0, -1]) cylinder(r = r0, h = h + 2); } }
// rotate a child built along +z so it points along +x
module along_x() { rotate([0, 90, 0]) children(); }

// ================= base (fixed) =================
module base() {
    v_depth = ball_d / 2 * sqrt(2) + ball_d / 2 - ball_gap;
    difference() {
        union() {
            rotate_extrude($fn = 192) polygon([
                [0, 0], [72, 0], [lip_r - 0.1, -2.2], [lip_r, -2.2], [lip_r, belt_z1 + 0.2],
                [drum_r, belt_z1], [drum_r, belt_z0], [lip_r, belt_z0 - 0.2], [lip_r, belt_z0 - 0.8],
                [80, belt_z0 - 2.8], [80, base_bot], [0, base_bot]]);
        }
        // hollow underneath (print orientation: top face down, this opens upward)
        difference() {
            translate([0, 0, base_bot - 1]) ring(28, 76, -base_top_t - base_bot + 1);
            for (a = [0 : 60 : 359]) rotate(a) translate([27, -2, base_bot - 2]) cube([51, 4, 40]);
            for (a = [30, 150, 270]) rotate(a) translate([54, -9, base_bot - 2]) cube([24, 18, 40]);
        }
        // V race
        rotate_extrude($fn = 192)
            polygon([[race_r - v_depth - 0.01, 0.01], [race_r + v_depth + 0.01, 0.01], [race_r, -v_depth]]);
        // well for the turntable boss
        translate([0, 0, kp_floor_top]) cylinder(r = 18, h = 20);
        // kingpin hole and head pocket
        translate([0, 0, base_bot - 1]) cylinder(d = m8, h = 20);
        translate([0, 0, base_bot - 1]) hexagon(m8_head_af, kp_floor_z - base_bot + 1);
        // tripod plate screws
        for (a = [90, 210, 330]) polar(23, a) translate([0, 0, base_bot - 1]) cylinder(d = m4_tap, h = 10);
        // belt clamp slot: both belt ends go in here and are held by a cable tie
        rotate(90) translate([70, -1.6, belt_z0 - 0.5]) cube([14, 3.2, belt_z1 - belt_z0 + 1]);
        rotate(90) for (s = [-1, 1]) translate([71.5, s * 5 - 1.5, belt_z0 - 0.5]) cube([3, 3, 12]);
    }
    // feet, on the three solid blocks
    difference() {
        for (a = [30, 150, 270]) polar(66, a) translate([0, 0, base_bot - 16]) cylinder(d = 16, h = 16.01);
        for (a = [30, 150, 270]) polar(66, a) translate([0, 0, base_bot - 17]) cylinder(d = m4_tap, h = 10);
    }
    // post the lower 608 inner ring sits on
    translate([0, 0, kp_floor_top - 0.01]) difference() {
        cylinder(d = 11.5, h = kp_post_top - kp_floor_top + 0.01);
        translate([0, 0, -1]) cylinder(d = m8, h = 10);
    }
}

// ================= tripod plate (fixed) =================
// Traps a 1/4 inch-20 nut, slid in from the side. The tripod screw comes up from below.
module tripod_plate() {
    h = 16;
    translate([0, 0, base_bot - h]) difference() {
        cylinder(d = 60, h = h);
        translate([0, 0, -1]) cylinder(d = 6.8, h = h + 2);
        // nut pocket and the slot it slides in by
        translate([0, 0, 6]) hexagon(qtr_nut_af, qtr_nut_h);
        translate([0, -qtr_nut_af / 2, 6]) cube([40, qtr_nut_af, qtr_nut_h]);
        // room above the nut for the screw tip
        translate([0, 0, 6]) cylinder(d = 9, h = 20);
        for (a = [90, 210, 330]) polar(23, a) {
            translate([0, 0, -1]) cylinder(d = m4, h = h + 2);
            translate([0, 0, -1]) cylinder(d = 8.5, h = 9);     // M4 x 16: 8 in the plate, 8 in the base
        }
    }
}

// ================= turntable (rotates in pan) =================
module pm_frame() { rotate(pm_ang) children(); }   // local u = radial, v = lateral

module turntable() {
    difference() {
        union() {
            translate([0, 0, z_tt]) cylinder(r = tt_r, h = tt_t - 5);
            translate([0, 0, z_T - 5 - 0.01]) cylinder(r1 = tt_r, r2 = tt_r - 5, h = 5.01);   // chamfer: room for the phone at 95 deg
            translate([0, 0, tt_boss_z0]) cylinder(r = tt_boss_r, h = z_tt - tt_boss_z0 + 0.01);
        }
        // bearing bores: upper from the top, lower from the bottom, shoulder between
        sh0 = lo_608_z + b608_w + pan_float;          // shoulder underside
        sh1 = up_608_z - pan_float;                   // shoulder top
        translate([0, 0, sh1]) cylinder(d = b608_od, h = 30);
        translate([0, 0, tt_boss_z0 - 1]) cylinder(d = b608_od, h = sh0 - tt_boss_z0 + 1);
        translate([0, 0, -30]) cylinder(d = 16, h = 60);
        // notch for the pan motor
        pm_frame() translate([notch_u0, -33, z_tt - 1]) cube([60, 66, tt_t + 2]);
        // pan motor mount screws (self-tapping, M4 x 10)
        pm_frame() for (s = [-1, 1]) translate([64, s * 20, z_tt + 3]) cylinder(d = m4_tap, h = 10);
        // arm foot screws, heads recessed in the underside
        for (p = arm_foot_holes()) translate([p[0], p[1], z_tt - 1]) {
            cylinder(d = m4, h = tt_t + 2);
            cylinder(d = 8.5, h = 4.5);
        }
        // electronics tray screws (self-tapping, M4 x 10)
        for (p = tray_holes()) translate([p[0], p[1], z_tt - 1]) cylinder(d = m4_tap, h = tt_t + 2);
        // cable hole from the tray to the pan motor
        translate([-50, -45, z_tt - 1]) cylinder(d = 10, h = 20);
    }
}

function arm_foot_holes() = [[xw - 14, 14], [xw - 14, -14], [xw - 46, 14], [xw - 46, -14]];

// ================= pan motor mount =================
module pan_motor_mount() {
    pm_frame() difference() {
        union() {
            // flange on the turntable top
            translate([mount_u0, -30, z_T]) cube([notch_u0 - mount_u0 + 4, 60, 5]);
            // inner wall down to the floor
            translate([notch_u0 + 0.5, -30, pm_face - 4]) cube([3.5, 60, z_T + 5 - (pm_face - 4)]);
            // floor
            translate([notch_u0 + 0.5, -30, pm_face - 4]) cube([124 - notch_u0, 60, 4]);
            // side walls
            for (s = [-1, 1]) translate([notch_u0 + 0.5, s > 0 ? 26 : -30, pm_face - 4])
                cube([124 - notch_u0, 4, z_T + 5 - (pm_face - 4)]);
            // idler bosses under the floor
            for (s = [-1, 1]) polar(id_r, s * id_ang) translate([0, 0, belt_z1 + 1]) cylinder(d = 7, h = pm_face - 4 - belt_z1 - 0.99);
        }
        // slotted screw holes in the flange: slide the mount outward to tension the belt
        for (s = [-1, 1]) hull() for (du = [-4, 4])
            translate([64 + du, s * 20, z_T - 1]) cylinder(d = m4, h = 10);
        // motor boss, shaft and screws
        translate([pm_r, 0, pm_face - 5]) cylinder(d = nema_boss + 1, h = 6);
        for (sx = [-1, 1], sy = [-1, 1]) translate([pm_r + sx * nema_pitch / 2, sy * nema_pitch / 2, pm_face - 5])
            cylinder(d = m3, h = 6);
        // idler screws (M3 x 16 from below, self-tapping into the boss)
        for (s = [-1, 1]) polar(id_r, s * id_ang) translate([0, 0, belt_z1]) cylinder(d = m3_tap, h = pm_face - belt_z1 - 0.8);
        // room for the motor body between the side walls
        translate([pm_r - nema_w / 2 - 0.5, -nema_w / 2 - 0.5, pm_face]) cube([nema_w + 1, nema_w + 1, 20]);
    }
}

// ================= arm (rotates in pan) =================
// Channel section: web across the tilt axis, two flanges toward -x, tilt motor inside.
module arm() {
    top_fl = z_A - boss_r - 10;        // flanges run full depth up to here
    difference() {
        union() {
            // web
            hull() {
                translate([xw - web_t, -arm_half_w, z_T]) cube([web_t, 2 * arm_half_w, 1]);
                translate([xw - web_t, -arm_half_w, z_A - 30]) cube([web_t, 2 * arm_half_w, 1]);
                translate([xw - web_t, 0, z_A]) along_x() cylinder(r = 20, h = web_t);
            }
            // flanges, rising into the boss
            for (s = [-1, 1]) hull() {
                translate([xw - fl_depth, s > 0 ? arm_half_w - fl_t : -arm_half_w, z_T]) cube([fl_depth, fl_t, top_fl - z_T]);
                translate([xw - boss_len, s > 0 ? arm_half_w - fl_t : -arm_half_w, z_A - 4]) cube([boss_len, fl_t, 1]);
            }
            for (s = [-1, 1]) hull() {
                translate([xw - boss_len, s > 0 ? arm_half_w - fl_t : -arm_half_w, top_fl - 20]) cube([boss_len, fl_t, 1]);
                translate([xw - boss_len, 0, z_A]) along_x() cylinder(r = boss_r, h = boss_len);
            }
            // bearing boss
            translate([xw - boss_len, 0, z_A]) along_x() cylinder(r = boss_r, h = boss_len);
            // back plate below the motor, boxes the lower arm
            translate([xw - fl_depth - 4, -arm_half_w, z_T]) cube([4.01, 2 * arm_half_w, z_A - tm_c - nema_w / 2 - 3 - z_T]);
            // foot
            difference() {
                translate([foot_x0, -arm_half_w, z_T]) cube([xw - foot_x0, 2 * arm_half_w, foot_t]);
                for (s = [-1, 1]) translate([foot_x0, s * arm_half_w, z_T - 1]) rotate(45) cube([12, 12, 20], center = true);
            }
        }
        // foot screws, nuts on top inside the channel
        for (p = arm_foot_holes()) translate([p[0], p[1], z_T - 1]) cylinder(d = m4, h = foot_t + 2);
        // near bearing seat in the web (open to +x), far seat at the boss end (open to -x)
        translate([xw - b608_w, 0, z_A]) along_x() cylinder(d = b608_od, h = b608_w + 1);
        translate([xw - boss_len - 1, 0, z_A]) along_x() cylinder(d = b608_od, h = b608_w + 1);
        translate([xw - boss_len - 1, 0, z_A]) along_x() cylinder(d = 16, h = boss_len + 2);
        // tilt motor: slotted for belt tension (slide down to tighten)
        tz = z_A - tm_c;
        for (sy = [-1, 1], sz = [-1, 1]) hull() for (dz = [-3, 3])
            translate([xw - web_t - 1, sy * nema_pitch / 2, tz + sz * nema_pitch / 2 + dz]) along_x() cylinder(d = m3, h = web_t + 2);
        hull() for (dz = [-3, 3]) translate([xw - web_t - 1, 0, tz + dz]) along_x() cylinder(d = nema_boss + 1, h = 3.5);
        hull() for (dz = [-3, 3]) translate([xw - web_t - 1, 0, tz + dz]) along_x() cylinder(d = 8, h = web_t + 2);
        // parking screw (M4 x 16, self-tapping into the web)
        translate([xw - web_t - 1, 0, z_A - park_r]) along_x() cylinder(d = m4_tap, h = web_t + 2);
        // cable hole through the web for the tilt motor lead
        translate([xw - web_t - 1, 0, z_T + 30]) along_x() cylinder(d = 10, h = web_t + 2);
    }
}

// ================= tilt drum (tilts; tilting coordinates) =================
module drum() {
    difference() {
        union() {
            // rim with the belt band and a chamfered lip toward the arm
            rotate([0, 90, 0]) rotate_extrude($fn = 192) polygon([
                [rim_in_r, dweb_x1], [lip_r, dweb_x1], [lip_r, belt_x1], [drum_r, belt_x1],
                [drum_r, belt_x0], [lip_r, drum_x0], [rim_in_r, drum_x0]]);
            // web
            translate([dweb_x0, 0, 0]) along_x() cylinder(r = rim_in_r + 0.5, h = dweb_x1 - dweb_x0);
            // hub, with a small boss that bears on the near bearing's inner ring
            translate([xw + 4, 0, 0]) along_x() cylinder(r = hub_r, h = hub_x1 - xw - 4);
            translate([xw + 1.6, 0, 0]) along_x() cylinder(r = 6.5, h = 2.5);
            // parking posts
            for (a = park_angles) rotate([-a, 0, 0]) translate([xw + 3, 0, -park_r]) along_x() cylinder(r = 5, h = dweb_x1 - xw - 3);
        }
        // lightening holes, clear of the parking posts
        for (a = [0, 60, 120, 300]) rotate([a - 90, 0, 0]) translate([dweb_x0 - 1, 0, 48]) along_x() cylinder(d = 26, h = 5);
        // axle, and a deep hex pocket that holds the nyloc nut
        translate([xw - 1, 0, 0]) along_x() cylinder(d = m8, h = 60);
        translate([hub_x1 - m8_nyloc_h, 0, 0]) along_x() rotate(30) hexagon(m8_head_af, 20);
        // saddle screws
        for (a = [45 : 90 : 359]) rotate([a, 0, 0]) translate([hub_x1 - 14, 0, 18]) along_x() cylinder(d = m4_tap, h = 15);
        // parking holes
        for (a = park_angles) rotate([-a, 0, 0]) translate([xw + 2, 0, -park_r]) along_x() cylinder(d = 4.6, h = 9);
        // belt end slots; a cable tie round the rim holds each end
        for (a = clamp_angles) rotate([a, 0, 0]) translate([drum_x0 - 1, -1.6, rim_in_r - 1]) cube([dweb_x0 - drum_x0 + 0.5, 3.2, 12]);
        for (a = clamp_angles) rotate([a, 0, 0]) for (s = [-1, 1]) translate([drum_x0 - 1, s * 7, 77.5]) along_x() cylinder(d = 3, h = 20, $fn = 16);
    }
}

// ================= saddle (tilts) =================
module saddle() {
    difference() {
        union() {
            hull() for (y = [-1, 1], z = [-1, 1])
                translate([sad_x0, y * (sad_len / 2 - 6), z * (sad_h / 2 - 6)]) along_x() cylinder(r = 6, h = sad_t);
            translate([hub_x1, 0, 0]) along_x() cylinder(r = hub_r, h = ped_len + 0.01);
        }
        translate([hub_x1 - 1, 0, 0]) along_x() cylinder(d = 10, h = ped_len + sad_t + 2);   // axle tip
        // 1/4 inch slot along the rail, split at the hub screws
        for (s = [-1, 1]) hull() for (y = [s * 30, s * 88])
            translate([sad_x0 - 1, y, 0]) along_x() cylinder(d = slot_w, h = sad_t + 2);
        translate([sad_x0 - 1, 0, 0]) along_x() cylinder(d = slot_w, h = sad_t + 2);
        // counterbored screws into the drum hub
        for (a = [45 : 90 : 359]) rotate([a, 0, 0]) translate([hub_x1 - 1, 0, 18]) along_x() {
            cylinder(d = m4, h = ped_len + sad_t + 2);
            translate([0, 0, 9]) cylinder(d = 8.5, h = 30);      // M4 x 16: 8 in the saddle, 8 in the drum
        }
        // two M4 holes for a dovetail clamp later
        for (y = [-20, 20]) translate([sad_x0 - 1, y, 20]) along_x() cylinder(d = m4, h = sad_t + 2);
    }
}

// ================= rail jaw: second contact for a long tube (tilts) =================
jaw_h = tube_foot;   // (est) same height as the optic's foot
module rail_jaw(y0 = 90) {
    translate([sad_x1, y0, 0]) difference() {
        translate([0, -18, -28]) cube([jaw_h, 36, 56]);
        // shallow V the tube rests in
        translate([jaw_h, 0, 0]) rotate([90, 0, 0]) linear_extrude(40, center = true)
            polygon([[0.01, -30], [-6, 0], [0.01, 30]]);
        // strap slots
        for (s = [-1, 1]) translate([4, -12, s * 22 - 2.5]) cube([jaw_h, 24, 5]);
        // M4 screw into a nut in the saddle slot gap behind
        translate([-1, 0, 0]) along_x() cylinder(d = m4, h = jaw_h + 2);
        translate([2.5, 0, 0]) along_x() cylinder(d = 8.5, h = 30);     // M4 x 16 with a nut behind the saddle
    }
}

// ================= phone strut (tilts) =================
// Slotted bar from the rear of the saddle to the phone's edge. Placeholder until
// the phone coupler is in hand (est).
strut_len = 90;
module phone_strut() {
    y0 = -sad_len / 2 + 20;       // bolted in the saddle slot near the rear end
    difference() {
        union() {
            translate([sad_x1, y0 - strut_len, -8]) cube([10, strut_len + 12, 16]);
            translate([sad_x1, y0 - strut_len - 6, -12]) cube([14, 12, 24]);
        }
        hull() for (y = [y0 - 35, y0]) translate([sad_x1 - 1, y, 0]) along_x() cylinder(d = m4, h = 12);
        hull() for (y = [y0 - 35, y0]) translate([sad_x1 + 2.5, y, 0]) along_x() cylinder(d = 8.5, h = 12);
        translate([sad_x1 + 4, y0 - strut_len - 7, -8]) cube([4, 14, 16]);   // strap slot at the tip
    }
}

// ================= electronics tray (rotates in pan) =================
function tray_holes() = [[-52, 40], [-24, 40], [-52, 64], [-24, 64]];
module elec_tray() {
    x0 = -62; y0 = 33; w = 48; d = 38; h = 24;
    difference() {
        translate([x0, y0, z_T]) cube([w, d, h]);
        translate([x0 + 2, y0 + 2, z_T + 2]) cube([w - 4, d - 4, h]);
        for (p = tray_holes()) translate([p[0], p[1], z_T - 1]) cylinder(d = m4, h = 5);
        translate([x0 - 1, y0 + d / 2 - 6, z_T + 8]) cube([4, 12, h]);   // cable exit
    }
}

// ================= spacers =================
module tilt_spacer() { ring(m8 / 2, 5.75, 20); }            // between the two tilt 608 inner rings
module pan_spacer()  { ring(m8 / 2, 5.75, pan_spacer_h); }  // between the two pan 608 inner rings

// ================= fit coupon =================
// 608 seats at 22.05 / 22.15 / 22.25 mm (1, 2, 3 dimples), an M8 head pocket,
// a 1/4 inch nut pocket, a NEMA boss recess and an M4 self-tapping hole.
module coupon() {
    difference() {
        translate([0, -16, 0]) cube([150, 32, 9]);
        for (i = [0 : 2]) translate([16 + i * 28, 0, 1.5]) {
            cylinder(d = 22.05 + 0.1 * i, h = 9);
            for (k = [0 : i]) translate([(k - i / 2) * 3, 13.5, 7]) cylinder(d = 1.6, h = 3, $fn = 16);
        }
        translate([100, -6, -1]) hexagon(m8_head_af, 6.5);
        translate([100, -6, -1]) cylinder(d = m8, h = 12);
        translate([100, 8, 3]) hexagon(qtr_nut_af, qtr_nut_h + 0.01);
        translate([126, 0, 6.5]) cylinder(d = nema_boss + 1, h = 3);
        translate([126, 0, -1]) cylinder(d = 8, h = 12);
        translate([144, 10, -1]) cylinder(d = m4_tap, h = 12);
    }
}

// ================= stand-ins (not printed) =================
module nema_ghost(shaft = true) {         // face on z = 0, body along +z, shaft along -z
    color("silver") {
        translate([-nema_w / 2, -nema_w / 2, 0]) cube([nema_w, nema_w, nema_len]);
        translate([0, 0, -2]) cylinder(d = nema_boss, h = 2.01);
        if (shaft) translate([0, 0, -nema_shaft]) cylinder(d = 5, h = nema_shaft);
    }
}
module pulley_ghost() { color("gold") cylinder(r = pul_flange_r, h = 17); }   // 16T, 6 mm belt, with hub

module pan_drive_ghosts() {
    pm_frame() {
        translate([pm_r, 0, pm_face]) nema_ghost(shaft = false);
        translate([pm_r, 0, belt_z0 - 2]) pulley_ghost();        // hub toward the motor
        for (s = [-1, 1]) polar(id_r, s * id_ang) {
            color("gold") translate([0, 0, belt_z1 + 1 - idler_h]) cylinder(r = idler_flange_r, h = idler_h);
            color("gray") translate([0, 0, belt_z1 + 1 - idler_h - 2.5]) cylinder(d = 5.5, h = 2.5);   // M3 head
        }
        for (sx = [-1, 1], sy = [-1, 1])   // M3 motor screw heads under the floor
            color("gray") translate([pm_r + sx * nema_pitch / 2, sy * nema_pitch / 2, pm_face - 4 - 3]) cylinder(d = 5.5, h = 3);
        for (s = [-1, 1]) color("gray") translate([64, s * 20, z_T + 5]) cylinder(d = 8, h = 3);   // flange screw heads
    }
}

module tilt_drive_ghosts() {
    tz = z_A - tm_c;
    translate([xw - web_t, 0, tz]) rotate([0, -90, 0]) nema_ghost(shaft = false);
    translate([xw + 0.5, 0, tz]) along_x() pulley_ghost();
    // motor screw heads on the web's +x face
    for (sy = [-1, 1], sz = [-1, 1]) color("gray")
        translate([xw, sy * nema_pitch / 2, tz + sz * nema_pitch / 2]) along_x() cylinder(d = 5.5, h = 3);
    // axle head and washer on the boss end
    color("gray") translate([xw - boss_len - 7, 0, z_A]) along_x() rotate(30) hexagon(m8_head_af, 7);
    // parking screw head inside the channel
    color("gray") translate([xw - web_t - 3, 0, z_A - park_r]) along_x() cylinder(d = 7, h = 3);
    // foot nuts
    for (p = arm_foot_holes()) color("gray") translate([p[0], p[1], z_T + foot_t]) hexagon(m4_nut_af, 3.2);
}

module electronics_ghost() { color("green") translate([-58, 37, z_T + 2]) cube([40, 30, 18]); }

// Optic stand-ins, tilting coordinates.
module tube_ghost() {
    color("white") translate([tube_x, -tube_rear, 0]) rotate([-90, 0, 0]) cylinder(d = tube_d, h = tube_len);
    color("gray") translate([sad_x1, -12, -12]) cube([tube_foot, 24, 24]);   // mounting foot
    color("black") translate([tube_x, -tube_rear, 0]) rotate([90, 0, 0]) cylinder(d = focuser_d, h = focuser_len + phone_gap);
    phone_ghost(tube_x, -tube_rear - focuser_len - phone_gap);
}
module cason_ghost() {
    color("darkslategray") translate([cas_x - cas_w / 2, cas_front - cas_len, -cas_h / 2]) cube([cas_w, cas_len, cas_h]);
    phone_ghost(cas_x, cas_front - cas_len - cas_phone_gap);
}
// Phone in a thick case, lens on the optic's axis, screen facing -y; back at y = y_back.
// landscape: camera end toward the arm, lens edge down (at alt 0).
// portrait:  camera end down (at alt 0), lens edge toward the arm.
module phone_ghost(x, y_back) {
    color("black", 0.8) translate([x, y_back - ph_t, 0])
        if (phone_pose == "portrait") translate([-ph_lens_edge, 0, -ph_lens_end]) cube([ph_w, ph_t, ph_l]);
        else translate([-ph_lens_end, 0, -ph_lens_edge]) cube([ph_l, ph_t, ph_w]);
}

// ================= groups =================
module rot_parts() { turntable(); pan_motor_mount(); arm(); elec_tray(); }
module tilt_parts() { drum(); saddle(); rail_jaw(); phone_strut(); }
module optic_ghost() { if (optic == "tube") tube_ghost(); else if (optic == "cason") cason_ghost(); }

module place_tilt(a = alt) { translate([0, 0, z_A]) rotate([a, 0, 0]) children(); }

module check_fixed() { base(); tripod_plate(); }
module check_rot()   { rot_parts(); pan_drive_ghosts(); tilt_drive_ghosts(); electronics_ghost(); }
module check_tilt(a = alt) { place_tilt(a) { tilt_parts(); optic_ghost(); } }

module assembly() {
    color("dimgray") base();
    color("gray") tripod_plate();
    color("silver") for (i = [0 : 12 : 359]) rotate(i) translate([race_r, 0, ball_gap - ball_d / 2]) sphere(d = ball_d, $fn = 20);
    color("darkorange") rot_parts();
    pan_drive_ghosts();
    tilt_drive_ghosts();
    electronics_ghost();
    place_tilt() {
        color("gold") drum();
        color("darkorange") { saddle(); rail_jaw(); phone_strut(); }
        optic_ghost();
    }
}

// ================= output: each part in its print orientation =================
if (part == "base")                 rotate([180, 0, 0]) base();                       // top face on the bed
else if (part == "tripod_plate")    translate([0, 0, -base_bot + 16]) tripod_plate();
else if (part == "turntable")       translate([0, 0, z_T]) rotate([180, 0, 0]) turntable();   // top face on the bed
else if (part == "pan_motor_mount") translate([0, 0, z_T + 5]) rotate([180, 0, 0]) rotate(-pm_ang) pan_motor_mount();
else if (part == "arm")             rotate([0, 90, 0]) translate([-xw, 0, 0]) arm();            // web's +x face on the bed
else if (part == "drum")            rotate([0, 90, 0]) translate([-dweb_x1, 0, 0]) drum();      // web face on the bed
else if (part == "saddle")          rotate([0, 90, 0]) translate([-sad_x1, 0, 0]) saddle();     // rail face on the bed
else if (part == "rail_jaw")        rotate([0, -90, 0]) translate([-sad_x1, -90, 0]) rail_jaw();
else if (part == "phone_strut")     rotate([0, -90, 0]) translate([-sad_x1, 0, 0]) phone_strut();
else if (part == "elec_tray")       translate([0, 0, -z_T]) elec_tray();
else if (part == "tilt_spacer")     tilt_spacer();
else if (part == "pan_spacer")      pan_spacer();
else if (part == "coupon")          coupon();
// assembly-coordinate single parts, for mass and centre-of-mass sums (tilting parts at alt)
else if (part == "raw_turntable")   turntable();
else if (part == "raw_pan_motor_mount") pan_motor_mount();
else if (part == "raw_arm")         arm();
else if (part == "raw_elec_tray")   elec_tray();
else if (part == "raw_drum")        place_tilt() drum();
else if (part == "raw_saddle")      place_tilt() saddle();
else if (part == "raw_rail_jaw")    place_tilt() rail_jaw();
else if (part == "raw_phone_strut") place_tilt() phone_strut();
else if (part == "check_fixed")     check_fixed();
else if (part == "check_rot")       check_rot();
else if (part == "check_tilt")      check_tilt();
else                                assembly();
