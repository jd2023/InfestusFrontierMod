# Shared working Nether workshop for demo.sh, capture and the engine regression.
# The client culls by 16-block section and always looks into the six sections around the camera's, so the shell fills
# its floor and roof sections and reaches one block into the chunks around it (load chunks 0..3 x -1..2 first). A
# thinner shell lets every view render the natural Nether outside, whose lava falls keep its sections recompiling.
fill 16 64 0 47 79 31 polished_blackstone_bricks
fill 15 80 -1 48 96 32 polished_blackstone_bricks
fill 17 80 1 46 88 30 air
fill 18 79 10 44 79 27 infestusfrontier:living_substrate[stage=mature]
setblock 20 88 5 shroomlight
setblock 20 88 13 shroomlight
setblock 20 88 21 shroomlight
setblock 20 88 28 shroomlight
setblock 28 88 5 shroomlight
setblock 28 88 13 shroomlight
setblock 28 88 21 shroomlight
setblock 28 88 28 shroomlight
setblock 36 88 5 shroomlight
setblock 36 88 13 shroomlight
setblock 36 88 21 shroomlight
setblock 36 88 28 shroomlight
setblock 44 88 5 shroomlight
setblock 44 88 13 shroomlight
setblock 44 88 21 shroomlight
setblock 44 88 28 shroomlight
setblock 20 79 12 shroomlight
setblock 20 79 20 shroomlight
setblock 20 79 27 shroomlight
setblock 28 79 12 shroomlight
setblock 28 79 20 shroomlight
setblock 28 79 27 shroomlight
setblock 36 79 12 shroomlight
setblock 36 79 20 shroomlight
setblock 36 79 27 shroomlight
setblock 44 79 12 shroomlight
setblock 44 79 20 shroomlight
setblock 44 79 27 shroomlight
setblock 22 80 16 infestusfrontier:thermal_heart{power:{heat:0,water:0,steam:0,charge:0,cycles:0},items:[{id:"infestusfrontier:heat_capsule",count:1},{},{},{}],discharge:0b}
setblock 23 80 16 infestusfrontier:heat_collector[facing=west]
setblock 23 79 16 lava
setblock 22 80 13 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"1. HEAT BODY"','"Heart + Collector"','"Lava below fin"','"Open heart to see"']}}
setblock 31 80 16 infestusfrontier:thermal_heart{power:{heat:0,water:0,steam:0,charge:0,cycles:0},items:[{},{},{},{}],discharge:0b}
setblock 32 80 16 infestusfrontier:heat_collector[facing=west]
setblock 32 79 16 lava
setblock 30 80 16 infestusfrontier:boiler_chamber[facing=east]
setblock 31 80 17 infestusfrontier:pressure_outlet[facing=north]
setblock 31 80 18 infestusfrontier:vascular_junction[north=intake,down=outlet]
fill 31 79 18 31 79 21 infestusfrontier:fluid_vein[sealed=true]
setblock 31 80 21 infestusfrontier:steam_driver
setblock 30 80 21 infestusfrontier:fracture_jaw[facing=north]{tank:{stored:1000,capacity:2000},cuts:0,ticks:0}
setblock 30 80 22 infestusfrontier:work_bed
setblock 30 80 20 diamond_ore
setblock 31 80 13 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"2. STEAM BODY"','"Boiler drinks water"','"from the Wellspring"','"Outlet pumps steam"']}}
# Imported water: the Wellspring receives Overworld batches; a Junction draws them into the steam boiler.
setblock 27 80 16 infestusfrontier:rift_wellspring{water:0}
setblock 27 80 15 infestusfrontier:rift_sac[facing=south]
setblock 28 80 16 infestusfrontier:rift_cistern[facing=west]
setblock 27 80 17 infestusfrontier:rift_cistern[facing=north]
setblock 29 80 16 infestusfrontier:vascular_junction[west=intake,east=outlet]
setblock 27 80 19 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"RIFT WELLSPRING"','"Water from the"','"Overworld Gullet"','"The only Nether water"']}}
setblock 29 80 24 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"STEAM MINING"','"Diamond in Work Bed"','"Replace ore ahead"','"to watch next cut"']}}
setblock 40 80 16 infestusfrontier:thermal_heart{power:{heat:0,water:16000,steam:0,charge:0,cycles:0},items:[{},{id:"infestusfrontier:charge_cell",count:1},{},{}],discharge:0b}
setblock 41 80 16 infestusfrontier:heat_collector[facing=west]
setblock 41 79 16 lava
setblock 39 80 16 infestusfrontier:boiler_chamber[facing=east]
setblock 40 80 15 infestusfrontier:generating_chamber[facing=south]
setblock 40 80 13 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"3. ELECTRIC BODY"','"Add Generator"','"Open heart: Charge"','"Cells carry power"']}}
# Growing one body: left to right each stage grafts one more chamber onto the same kind of heart.
fill 27 79 6 45 79 8 infestusfrontier:living_substrate[stage=mature]
setblock 28 80 7 infestusfrontier:thermal_heart
setblock 32 80 7 infestusfrontier:thermal_heart
setblock 33 80 7 infestusfrontier:heat_collector[facing=west]
setblock 33 79 7 lava
setblock 36 80 7 infestusfrontier:thermal_heart
setblock 37 80 7 infestusfrontier:heat_collector[facing=west]
setblock 37 79 7 lava
setblock 35 80 7 infestusfrontier:boiler_chamber[facing=east]
setblock 40 80 7 infestusfrontier:thermal_heart{power:{heat:0,water:16000,steam:0,charge:0,cycles:0},items:[{},{},{},{}],discharge:0b}
setblock 41 80 7 infestusfrontier:heat_collector[facing=west]
setblock 41 79 7 lava
setblock 39 80 7 infestusfrontier:boiler_chamber[facing=east]
setblock 40 80 6 infestusfrontier:generating_chamber[facing=south]
setblock 44 80 7 infestusfrontier:thermal_heart{power:{heat:0,water:16000,steam:0,charge:0,cycles:0},items:[{},{},{},{}],discharge:0b}
setblock 45 80 7 infestusfrontier:heat_collector[facing=west]
setblock 45 79 7 lava
setblock 43 80 7 infestusfrontier:boiler_chamber[facing=east]
setblock 44 80 6 infestusfrontier:generating_chamber[facing=south]
setblock 44 80 8 infestusfrontier:pressure_outlet[facing=north]
setblock 30 80 9 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"GROWING ONE BODY"','"Heart alone, then"','"each chamber grafts"','"and reshapes it"']}}
setblock 35 80 9 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"ONE LIVING BODY"','"Parts face the core"','"Remove a chamber"','"to stop that stage"']}}
setblock 22 80 23 infestusfrontier:vigil_nest{tank:{stored:16000,capacity:16000},mask:16,paid:0,enabled:0b,egg:1b}
setblock 21 80 23 infestusfrontier:vigil_feeder
setblock 23 80 23 infestusfrontier:vigil_feeder
setblock 22 80 22 infestusfrontier:vigil_feeder
setblock 22 80 24 infestusfrontier:vigil_feeder
setblock 22 80 26 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"VIGIL NEST"','"Egg and biomass in"','"Open: select chunks"','"then Wake"']}}
setblock 36 80 25 chest{Items:[{Slot:0b,id:"infestusfrontier:thermal_heart",count:1},{Slot:1b,id:"infestusfrontier:heat_collector",count:1},{Slot:2b,id:"infestusfrontier:boiler_chamber",count:1},{Slot:3b,id:"infestusfrontier:generating_chamber",count:1},{Slot:4b,id:"infestusfrontier:pressure_outlet",count:1},{Slot:5b,id:"infestusfrontier:heat_capsule",count:1},{Slot:6b,id:"infestusfrontier:charge_cell",count:1},{Slot:7b,id:"infestusfrontier:vigil_egg",count:1},{Slot:8b,id:"minecraft:water_bucket",count:1},{Slot:9b,id:"infestusfrontier:biomass_bucket",count:1},{Slot:10b,id:"minecraft:diamond_ore",count:16},{Slot:11b,id:"infestusfrontier:biomass_bucket",count:1},{Slot:12b,id:"infestusfrontier:biomass_bucket",count:1},{Slot:13b,id:"infestusfrontier:biomass_bucket",count:1},{Slot:14b,id:"infestusfrontier:biomass_bucket",count:1},{Slot:15b,id:"infestusfrontier:biomass_bucket",count:1},{Slot:16b,id:"infestusfrontier:biomass_bucket",count:1},{Slot:17b,id:"infestusfrontier:biomass_bucket",count:1},{Slot:18b,id:"infestusfrontier:biomass_bucket",count:1}]}
setblock 36 80 26 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"SUPPLIES"','"Boilers start full"','"Refill outer faces"','"with water buckets"']}}
fill 26 79 4 29 83 4 obsidian
fill 27 80 4 28 82 4 nether_portal[axis=x]
setblock 25 80 6 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"OVERWORLD"','"Step into portal"','"Carry hot capsules"','"and charged cells"']}}
execute in minecraft:overworld run fill 220 -61 22 228 -61 29 polished_blackstone_bricks
execute in minecraft:overworld run fill 222 -61 24 225 -57 24 obsidian
execute in minecraft:overworld run fill 223 -60 24 224 -58 24 nether_portal[axis=x]
execute in minecraft:overworld run fill 229 -61 20 238 -61 29 polished_blackstone_bricks
execute in minecraft:overworld run setblock 232 -61 25 infestusfrontier:living_substrate[stage=mature]
execute in minecraft:overworld run setblock 232 -60 25 infestusfrontier:rift_gullet{water:0,tank:{stored:4000,capacity:4000},destination:{dimension:"minecraft:the_nether",pos:[I;27,80,16]}}
execute in minecraft:overworld run setblock 232 -60 24 infestusfrontier:rift_sac[facing=south]
execute in minecraft:overworld run setblock 233 -60 25 infestusfrontier:rift_cistern[facing=west]
execute in minecraft:overworld run setblock 232 -60 26 infestusfrontier:rift_cistern[facing=north]
execute in minecraft:overworld run fill 234 -60 23 238 -60 27 stone
execute in minecraft:overworld run fill 235 -60 24 237 -60 26 water
execute in minecraft:overworld run setblock 234 -61 25 infestusfrontier:living_substrate[stage=mature]
execute in minecraft:overworld run setblock 234 -60 25 infestusfrontier:vascular_junction[east=intake,west=outlet]
execute in minecraft:overworld run setblock 231 -60 22 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"RIFT GULLET"','"Pool > Junction"','"> Cistern. Sends"','"to Nether Wellspring"']}}
execute in minecraft:overworld run setblock 221 -60 23 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"NETHER WORKSHOP"','"Working multiblocks"','"Heat > Steam > FE"','"Step into portal"']}}

setblock 24 80 26 oak_sign[rotation=8]{is_waxed:1b,front_text:{messages:['"KEEP VIGIL FED"','"Starvation kills"','"To grow: an egg"','"and 8,000 BU"']}}
