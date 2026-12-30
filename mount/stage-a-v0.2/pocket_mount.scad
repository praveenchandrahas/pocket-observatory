// Pocket Observatory - motorised pan-tilt head for the OnePlus 12R, Stage A (v0.2, untested)
// Units: millimetres. OpenSCAD 2021 or later.
//
// Set `part` to one of:
//   base | tripod_plate | turntable | arm_motor | arm_pivot | cradle | keeper | coupon
// to get that part in its print orientation, or "assembly" to see it all.
part = "assembly";

assembly_alt = 50;   // altitude shown in the assembly view (0 = horizon, 90 = zenith)

$fn = 96;

// ---------- Phone and cradle ----------
phone_w = 75.3;      // OnePlus 12R, bare
phone_l = 163.3;
phone_t = 8.8;
cradle_in_w = 84;    // inner width: room for a case, pad the slack with foam tape
lip_t   = 3;
plate_t = 3;
lip_h   = 12;        // lip height above the plate
cradle_y0 = -86;     // bottom end (outer face of the end ledge), measured from the tilt axis
cradle_y1 = 40;      // top end; the camera end of the phone overhangs this
axis_z  = plate_t + phone_t/2;   // tilt axis height above the cradle's outer face
hub_len = 8;
hub_r   = 7;

// ---------- 28BYJ-48 geared stepper ----------
m_body_d    = 28.4;
m_depth     = 19.5;
m_ear_pitch = 35;    // between the two mounting holes
m_shaft_off = 8;     // shaft is 8 mm off the body centre
m_boss_d    = 9.6;   // clearance for the 9 mm boss around the shaft
shaft_d     = 5.0;
shaft_flat  = 3.0;   // across the two flats
fit         = 0.2;   // clearance added to the shaft socket; tune with the coupon

// ---------- Screws ----------
m4     = 4.4;        // clearance hole
m4_tap = 3.5;        // hole an M4 screw cuts its own thread into

// ---------- Ball race (pan axis) ----------
ball_d   = 6;        // loose steel balls; 6.35 mm (1/4 in) bicycle balls also work
race_r   = 57;       // radius of the ball circle
ball_gap = 2.5;      // gap the balls hold between base and turntable

// ---------- Base ----------
base_r = 66;
base_t = 10;
boss_d = 14;         // shaft boss that rises through the turntable

// ---------- Turntable and arms ----------
tt_r   = 72;         // wider than the arms, so the keepers can hook over its rim
tt_t   = 6;
arm_gap  = 1;
arm_in   = cradle_in_w/2 + lip_t + hub_len + arm_gap;   // inner face of each arm (54)
arm_t    = 6;
arm_thin = 3;        // motor seat thickness on the motor arm
arm_w    = 50;
axis_h   = 112;      // tilt axis above the turntable top
foot_len = 30;
foot_t   = 6;
foot_bolt_x = 40;
foot_bolt_y = 15;

// ---------- Keepers (stop the turntable lifting off the base) ----------
keeper_r    = 84;    // radius of the keeper screw, on each base foot
keeper_w    = 20;
keeper_gap  = 2;     // radial gap to the turntable rim
keeper_lift = 0.7;   // gap above the turntable top

z_tt  = ball_gap;            // turntable underside, in assembly coordinates (base top = 0)
z_top = ball_gap + tt_t;     // turntable top

// ================= helpers =================

// Socket for the double-flatted 5 mm shaft, along +z from z = 0.
module d_socket(depth, c = fit) {
    intersection() {
        cylinder(d = shaft_d + c, h = depth);
        translate([-(shaft_d + c + 1)/2, -(shaft_flat + c)/2, 0])
            cube([shaft_d + c + 1, shaft_flat + c, depth]);
    }
}

// Rough motor shape, for the assembly view only. Mounting face on z = 0, shaft along -z...
// here: body along +z, shaft along -z, shaft axis at the origin.
module motor_ghost(shaft = true) {
    color("silver") {
        translate([0, -m_shaft_off, 0]) cylinder(d = 28, h = 19);
        translate([-21, -m_shaft_off - 3.5, 0]) cube([42, 7, 0.8]);
        if (shaft) {
            translate([0, 0, -1.5]) cylinder(d = 9, h = 1.5);
            translate([0, 0, -10]) cylinder(d = 5, h = 10);
        }
    }
    color("royalblue") translate([-7.3, -m_shaft_off - 18, 0.5]) cube([14.6, 8, 17]);
}

// ================= base =================
// Assembly coordinates: top surface at z = 0, body below.
module base() {
    v_depth = ball_d/2 * sqrt(2) + ball_d/2 - ball_gap;   // 90 degree V so the balls stand ball_gap proud
    boss_h  = ball_gap + tt_t - 0.5;
    difference() {
        union() {
            translate([0, 0, -base_t]) cylinder(r = base_r, h = base_t);
            cylinder(d = boss_d, h = boss_h);
            for (a = [30, 150, 270]) rotate(a)
                translate([base_r - 4, -12, -base_t]) cube([28, 24, 5]);
        }
        // V race for the balls
        rotate_extrude()
            polygon([[race_r - v_depth - 0.01, 0.01], [race_r + v_depth + 0.01, 0.01], [race_r, -v_depth]]);
        // shaft socket, entered from the top of the boss
        translate([0, 0, -2]) d_socket(boss_h + 2.01);
        translate([0, 0, boss_h - 1.7]) cylinder(d = m_boss_d + 0.2, h = 2);
        // tripod plate screws, from below
        for (a = [90, 210, 330]) rotate(a)
            translate([22, 0, -base_t - 0.01]) cylinder(d = m4_tap, h = 7.5);
        // foot holes: keeper screws, or for screwing the base down to a board
        for (a = [30, 150, 270]) rotate(a)
            translate([keeper_r, 0, -base_t - 1]) cylinder(d = 4.5, h = 8);
    }
}

// ================= tripod plate =================
// Sits under the base and traps a 1/4 inch nut for a tripod screw.
module tripod_plate() {
    plate_h = 8;
    nut_af  = 11.4;   // 7/16 inch across flats plus clearance
    nut_h   = 6.2;
    translate([0, 0, -base_t - plate_h]) difference() {
        cylinder(d = 60, h = plate_h);
        translate([0, 0, -1]) cylinder(d = 6.8, h = plate_h + 2);
        translate([0, 0, plate_h - nut_h]) cylinder(d = nut_af / cos(30), h = nut_h + 1, $fn = 6);
        for (a = [90, 210, 330]) rotate(a) translate([22, 0, 0]) {
            translate([0, 0, -1]) cylinder(d = m4, h = plate_h + 2);
            translate([0, 0, -0.01]) cylinder(d = 8.5, h = 3.5);
        }
    }
}

// ================= turntable =================
// Flat underside rides on the balls. Pan motor bolts on top, shaft down.
module turntable() {
    translate([0, 0, z_tt]) difference() {
        cylinder(r = tt_r, h = tt_t);
        translate([0, 0, -1]) cylinder(d = boss_d + 2, h = tt_t + 2);
        for (s = [-1, 1])
            translate([s * m_ear_pitch/2, -m_shaft_off, -1]) cylinder(d = m4_tap, h = tt_t + 2);
        for (sx = [-1, 1], sy = [-1, 1])
            translate([sx * foot_bolt_x, sy * foot_bolt_y, -1]) cylinder(d = m4_tap, h = tt_t + 2);
    }
}

// ================= arms =================
// Arm coordinates: origin on the turntable top, under the tilt axis. +x is outward.
module arm_profile(top, thin_from) {
    // 2D: u = distance outward from the arm's inner face, v = height
    union() {
        polygon([[-(foot_len - arm_t), 0], [arm_t, 0], [arm_t, thin_from],
                 [0, thin_from], [0, foot_t + 10], [-10, foot_t], [-(foot_len - arm_t), foot_t]]);
        translate([0, thin_from - 0.01]) square([thin_from < top ? arm_thin : arm_t, top - thin_from + 0.01]);
    }
}

module arm_blank(top, thin_from) {
    translate([arm_in, 0, 0]) rotate([90, 0, 0])
        linear_extrude(arm_w, center = true) arm_profile(top, thin_from);
}

module foot_holes() {
    for (sy = [-1, 1])
        translate([foot_bolt_x, sy * foot_bolt_y, -1]) cylinder(d = m4, h = foot_t + 12);
}

// Arm on the +x side: carries the tilt motor on its outer face.
module arm_motor() {
    top = axis_h + m_shaft_off + m_body_d/2 + 2;
    difference() {
        arm_blank(top, axis_h - 14);
        foot_holes();
        translate([arm_in - 1, 0, axis_h]) rotate([0, 90, 0]) cylinder(d = m_boss_d, h = arm_t + 2);
        for (sy = [-1, 1])
            translate([arm_in - 1, sy * m_ear_pitch/2, axis_h + m_shaft_off])
                rotate([0, 90, 0]) cylinder(d = m4, h = arm_t + 2);
    }
}

// Arm on the -x side: plain pivot hole for an M4 screw.
module arm_pivot() {
    top = axis_h + 10;
    mirror([1, 0, 0]) difference() {
        arm_blank(top, top);
        foot_holes();
        translate([arm_in - 1, 0, axis_h]) rotate([0, 90, 0]) cylinder(d = m4, h = arm_t + 2);
    }
}

// ================= cradle =================
// Cradle coordinates: x across the phone, y along it (0 at the tilt axis),
// z = 0 on the outer face of the plate the screen rests against.
module hub() {
    hull() {
        translate([-hub_len/2, -hub_r, 0]) cube([hub_len, 2*hub_r, 0.01]);
        translate([0, 0, axis_z]) rotate([0, 90, 0]) cylinder(r = hub_r, h = hub_len, center = true);
    }
}

module cradle() {
    w_out = cradle_in_w + 2*lip_t;
    len   = cradle_y1 - cradle_y0;
    difference() {
        union() {
            translate([-w_out/2, cradle_y0, 0]) cube([w_out, len, plate_t]);
            for (s = [-1, 1])
                translate([s * (cradle_in_w/2 + lip_t/2) - lip_t/2, cradle_y0, 0])
                    cube([lip_t, len, plate_t + lip_h]);
            translate([-w_out/2, cradle_y0, 0]) cube([w_out, lip_t, plate_t + lip_h]);
            for (s = [-1, 1]) translate([s * (w_out/2 + hub_len/2 - 0.01), 0, 0]) hub();
        }
        // windows, so most of the screen stays reachable
        translate([-30, cradle_y0 + 14, -1]) cube([60, -10 - (cradle_y0 + 14), plate_t + 2]);
        translate([-30, 10, -1]) cube([60, cradle_y1 - 12 - 10, plate_t + 2]);
        // motor shaft socket in the +x hub
        translate([w_out/2 + hub_len, 0, axis_z]) rotate([0, -90, 0]) d_socket(7.5);
        // pivot screw hole in the -x hub
        translate([-(w_out/2 + hub_len) - 0.01, 0, axis_z]) rotate([0, 90, 0]) cylinder(d = m4_tap, h = 10);
        // notches that locate two rubber bands or straps
        for (s = [-1, 1], y = [-55, 25])
            translate([s * w_out/2 - 1, y - 3, -1]) cube([2, 6, plate_t + lip_h + 2]);
        // holes for trim weights (an M4 screw with a few nuts)
        for (x = [-20, 20]) translate([x, cradle_y1 - 6, -1]) cylinder(d = m4, h = plate_t + 2);
    }
}

// ================= keeper =================
// Three of these bolt to the base feet and hook over the turntable rim, so the head
// cannot lift off the base. Assembly coordinates, on the foot at angle 0.
module keeper() {
    r_in  = tt_r + keeper_gap;
    z_lip = z_top + keeper_lift;
    difference() {
        rotate([90, 0, 0]) linear_extrude(keeper_w, center = true)
            polygon([[r_in, -5], [keeper_r + 6, -5], [keeper_r + 6, 0], [r_in + 5, 0],
                     [r_in + 5, z_lip + 3.3], [tt_r - 3.5, z_lip + 3.3], [tt_r - 3.5, z_lip], [r_in, z_lip]]);
        translate([keeper_r, 0, -6]) cylinder(d = m4, h = 8);
    }
}

// ================= fit coupon =================
// Three shaft sockets with 0.1, 0.2 and 0.3 mm clearance (1, 2, 3 dimples).
module coupon() {
    difference() {
        translate([-21, -8, 0]) cube([42, 16, 9]);
        for (i = [0 : 2]) translate([(i - 1) * 13, 0, 1.5]) {
            d_socket(8, 0.1 * (i + 1));
            for (k = [0 : i]) translate([(k - i/2) * 2.5, 6, 6.5]) cylinder(d = 1.6, h = 3, $fn = 16);
        }
    }
}

// ================= assembly =================
module assembly(alt = assembly_alt) {
    color("dimgray") base();
    color("dimgray") for (a = [30, 150, 270]) rotate(a) keeper();
    color("gray") tripod_plate();
    color("silver") for (i = [0 : 11 : 359]) rotate(i) translate([race_r, 0, ball_gap - ball_d/2]) sphere(d = ball_d, $fn = 24);
    color("darkorange") turntable();
    translate([0, 0, z_top]) {
        color("darkorange") { arm_motor(); arm_pivot(); }
        // pan motor: body up, shaft down
        motor_ghost();
        // tilt motor: on the outer face of the motor arm, shaft pointing inward, body centre above the shaft
        tilt_motor_place() motor_ghost();
        translate([0, 0, axis_h]) rotate([90 - alt, 0, 0]) translate([0, 0, -axis_z]) {
            color("gold") cradle();
            color("black", 0.6) translate([-phone_w/2, cradle_y0 + lip_t, plate_t]) cube([phone_w, phone_l, phone_t]);
        }
    }
}

// ================= clearance checks (development aid) =================
module tilt_motor_place() {
    translate([arm_in + arm_thin, 0, axis_h])
        multmatrix([[0, 0, 1, 0], [-1, 0, 0, 0], [0, -1, 0, 0]]) children();
}

// Everything that does not tilt, with screw heads and nuts, in assembly coordinates.
module check_static() {
    base();
    turntable();
    translate([0, 0, z_top]) {
        arm_motor();
        arm_pivot();
        motor_ghost(shaft = false);
        tilt_motor_place() motor_ghost(shaft = false);
        // pan motor screw heads
        for (s = [-1, 1]) translate([s * m_ear_pitch/2, -m_shaft_off, 0.8]) cylinder(d = 8, h = 3.2);
        // arm foot screw heads
        for (sx = [-1, 1], sy = [-1, 1]) translate([sx * foot_bolt_x, sy * foot_bolt_y, foot_t]) cylinder(d = 8, h = 3.2);
        // tilt motor nuts on the inner face of the motor arm
        for (sy = [-1, 1]) translate([arm_in - 3.2, sy * m_ear_pitch/2, axis_h + m_shaft_off])
            rotate([0, 90, 0]) cylinder(d = 8.1, h = 3.2, $fn = 6);
    }
}

// Everything that tilts: cradle plus a phone in a thick case.
module check_moving(alt = assembly_alt) {
    translate([0, 0, z_top + axis_h]) rotate([90 - alt, 0, 0]) translate([0, 0, -axis_z]) {
        cradle();
        translate([-cradle_in_w/2 + 0.5, cradle_y0 + lip_t + 0.2, plate_t + 0.2]) cube([cradle_in_w - 1, phone_l + 3, 12]);
    }
}

// ================= output =================
if (part == "base")              translate([0, 0, base_t]) base();
else if (part == "tripod_plate") translate([0, 0, base_t + 8]) tripod_plate();
else if (part == "turntable")    translate([0, 0, -z_tt]) turntable();
else if (part == "arm_motor")    translate([0, 0, arm_w/2]) rotate([-90, 0, 0]) arm_motor();
else if (part == "arm_pivot")    translate([0, 0, arm_w/2]) rotate([-90, 0, 0]) arm_pivot();
else if (part == "cradle")       cradle();
else if (part == "keeper")       translate([0, 0, keeper_w/2]) rotate([-90, 0, 0]) translate([-(tt_r + keeper_gap), 0, 0]) keeper();
else if (part == "coupon")       coupon();
else if (part == "check_static") check_static();
else if (part == "check_keepers") for (a = [30, 150, 270]) rotate(a) keeper();
else if (part == "check_moving") check_moving();
else                             assembly();
