INSERT INTO public.device_family (standard, id, display_name, weee_10, weee_6, explanation)
SELECT fields[1]::boolean, fields[2]::bigint, fields[3], fields[4], fields[5],
       NULLIF(fields[6], E'\\N')
FROM (
    SELECT string_to_array(row_data, E'\t') AS fields
    FROM regexp_split_to_table(btrim($data$
f	1	Central Heating	Large household appliances	Large equipment	(household installed)
f	2	Photovoltaic Panels	Consumer equipment	Large equipment	(incl. inverters)
f	101	Professional Heating & Ventilation	Large household appliances	Large equipment	(excl. cooling equipment)
t	102	Dishwashers	Large household appliances	Large equipment	\N
t	103	Kitchen equipment	Large household appliances	Large equipment	(e.g. large furnaces, ovens, cooking equipment)
t	104	Washing Machines	Large household appliances	Large equipment	(incl. combined dryers)
t	105	Dryers	Large household appliances	Large equipment	(wash dryers, centrifuges)
t	106	Household Heating & Ventilation	Large household appliances	Large equipment	(e.g. hoods, ventilators, space heaters)
t	108	Fridges	Large household appliances	Temperature exchange equipment	(incl. combi-fridges)
t	109	Freezers	Large household appliances	Temperature exchange equipment	\N
t	111	Air Conditioners	Large household appliances	Temperature exchange equipment	(household installed and portable)
t	112	Other cooling equipment	Large household appliances	Temperature exchange equipment	(e.g. dehumidifiers, heat pump dryers)
f	113	Professional cooling equipment	Large household appliances	Temperature exchange equipment	(e.g. large air conditioners, cooling displays)
t	114	Microwaves	Large household appliances	Small equipment	(incl. combined, excl. grills)
t	201	Other small household equipment	Small household appliances	Small equipment	(e.g. small ventilators, irons, clocks, adapters)
t	202	Equipment for food preparation	Small household appliances	Small equipment	(e.g. toaster, grills, food processing, frying pans)
t	203	Small household equipment for hot water preparation	Small household appliances	Small equipment	(e.g. coffee, tea, water cookers)
t	204	Vacuum Cleaners	Small household appliances	Small equipment	(excl. professional)
t	205	Personal Care equipment	Small household appliances	Small equipment	(e.g. toothbrushes, hairdryers, razors)
t	301	Small IT equipment	IT and telecommunications equipment	Small IT	(e.g. routers, mice, keyboards, external drives & accessories)
t	302	Desktop PCs	IT and telecommunications equipment	Small IT	(excl. monitors, accessories)
t	303	Laptops	IT and telecommunications equipment	Screens and monitors	(incl. tablets)
t	304	Printers	IT and telecommunications equipment	Small IT	(e.g. scanners, multi -functionals, faxes)
t	305	Telecommunication equipment	IT and telecommunications equipment	Small IT	(e.g. cordless phones, answering machines)
t	306	Mobile Phones	IT and telecommunications equipment	Small IT	(incl. smartphones, pagers)
f	307	Professional IT equipment	IT and telecommunications equipment	Large equipment	(e.g. servers, routers, data storage, copiers)
t	308	Cathode Ray Tube Monitors	IT and telecommunications equipment	Screens and monitors	\N
t	309	Flat Display Panel Monitors	IT and telecommunications equipment	Screens and monitors	(LCD, LED)
t	401	Small Consumer Electronics	Consumer equipment	Small equipment	(e.g. headphones, remote controls)
t	402	Portable Audio & Video	Consumer equipment	Small equipment	(e.g. MP3, e-readers, car navigation)
t	403	Music Instruments, Radio, Hi-Fi	Consumer equipment	Small equipment	(incl. audio sets)
t	404	Video	Consumer equipment	Small equipment	(e.g. Video recorders, DVD, Blue Ray, set-top boxes) and projectors
t	405	Speakers	Consumer equipment	Small equipment	\N
t	406	Cameras	Consumer equipment	Small equipment	(e.g. camcorders, photo & digital still cameras)
t	407	Cathode Ray Tube TVs	Consumer equipment	Screens and monitors	\N
t	408	Flat Display Panel TVs	Consumer equipment	Screens and monitors	(LCD, LED, Plasma)
t	501	Small lighting equipment	Lighting equipment	Small equipment	(excl. LED & incandescent)
t	502	Compact Fluorescent Lamps	Lighting equipment	Lamps	(incl. retrofit & non-retrofit)
t	503	Straight Tube Fluorescent Lamps	Lighting equipment	Lamps	\N
f	504	Special Lamps	Lighting equipment	Lamps	(e.g. professional mercury, high & low pressure sodium)
t	505	LED Lamps	Lighting equipment	Lamps	(incl. retrofit LED lamps)
t	506	Household Luminaires	Lighting equipment	Small equipment	(incl. household incandescent fittings & household LED luminaires)
f	507	Professional Luminaires	Lighting equipment	Small equipment	(offices, public space, industry)
t	601	Household Tools	Electrical and electronic tools	Small equipment	(e.g. drills, saws, high pressure cleaners, lawn mowers)
f	602	Professional Tools	Electrical and electronic tools	Large equipment	(e.g. for welding, soldering, milling)
t	701	Toys	Toys	Small equipment	(e.g. car racing sets, electric trains, music toys, biking computers, drones)
t	702	Game Consoles	Toys	Small IT	\N
t	703	Leisure equipment	Toys	Large equipment	(e.g. sports equipment, electric bikes, juke boxes)
t	801	Household medical equipment	Medical devices	Small equipment	(e.g. thermometers, blood pressure meters)
f	802	Professional medical equipment	Medical devices	Large equipment	(e.g. hospital, dentist, diagnostics)
t	901	Household Monitoring & Control equipment	Monitoring and control instruments	Small equipment	(alarm, heat, smoke, excl. screens)
f	902	Professional Monitoring & Control equipment	Monitoring and control instruments	Large equipment	(e.g. laboratory, control panels)
f	1001	Non-cooled Dispensers	Automatic dispensers	Large equipment	(e.g. for vending, hot drinks, tickets, money)
f	1002	Cooled Dispensers	Automatic dispensers	Temperature exchange equipment	(e.g. for vending, cold drinks)
$data$, E'\r\n'), E'\r?\n') AS row_data
) AS rows;

INSERT INTO public.device_type (device_family, id, display_name, service_hub_urn)
SELECT fields[1]::bigint, fields[2]::bigint, fields[3], fields[4]
FROM (
    SELECT string_to_array(row_data, E'\t') AS fields
    FROM regexp_split_to_table(btrim($data$
109	63	Ice cube maker	urn:care2repair:category:30
111	64	Air conditioner	urn:care2repair:category:31
111	65	Air freshener / Air purifier	urn:care2repair:category:32
112	66	Dehumidifier	urn:care2repair:category:33
112	67	Wash dryer (heat pump)	urn:care2repair:category:34
114	68	Microwave /  Combi oven	urn:care2repair:category:35
201	69	Air pump	urn:care2repair:category:36
201	70	Alarm clock	urn:care2repair:category:37
201	71	Baby monitor	urn:care2repair:category:38
201	72	Battery	urn:care2repair:category:39
201	73	Battery charger	urn:care2repair:category:40
201	74	Bicycle battery	urn:care2repair:category:41
202	121	Electric pan	urn:care2repair:category:88
201	75	Charger	urn:care2repair:category:42
201	76	Clock	urn:care2repair:category:43
201	77	Cooking timer	urn:care2repair:category:44
201	78	Cool box	urn:care2repair:category:45
201	79	Digital photo frame	urn:care2repair:category:46
201	80	Dimmer	urn:care2repair:category:47
201	81	Doorbell	urn:care2repair:category:48
201	82	Electric blanket	urn:care2repair:category:49
201	83	Fan	urn:care2repair:category:50
201	84	Heating pad / heat cushion	urn:care2repair:category:51
201	85	Humidifier	urn:care2repair:category:52
201	86	Iron	urn:care2repair:category:53
201	87	Laminator	urn:care2repair:category:54
201	88	Multimeter	urn:care2repair:category:55
201	89	Pencil sharpener	urn:care2repair:category:56
201	90	Personal scale	urn:care2repair:category:57
201	91	Polisher	urn:care2repair:category:58
201	92	Pond pump	urn:care2repair:category:59
201	93	Power cabel	urn:care2repair:category:60
201	94	Power cable reel	urn:care2repair:category:61
201	95	Power extension	urn:care2repair:category:62
201	96	Power supply	urn:care2repair:category:63
201	97	Powerbank	urn:care2repair:category:64
201	98	Pruning shears / Garden shears	urn:care2repair:category:65
201	99	Stapler	urn:care2repair:category:66
201	100	Steam appliance (for textiles)	urn:care2repair:category:67
201	101	Steam iron / Steam ironing station	urn:care2repair:category:68
201	102	Thermostat	urn:care2repair:category:69
201	103	Time switch	urn:care2repair:category:70
201	104	Transformer	urn:care2repair:category:71
201	105	Travel alarm clock	urn:care2repair:category:72
201	106	Typewriter	urn:care2repair:category:73
201	107	Ultrasonic cleaner	urn:care2repair:category:74
201	108	Water pump	urn:care2repair:category:75
201	109	Weather station	urn:care2repair:category:76
201	110	Window wiper	urn:care2repair:category:77
201	111	Wrist watch	urn:care2repair:category:78
202	112	Air fryer	urn:care2repair:category:79
202	113	Blender	urn:care2repair:category:80
202	114	Bread maker	urn:care2repair:category:81
202	115	Chopper	urn:care2repair:category:82
202	116	Citrus press	urn:care2repair:category:83
202	117	Coffee grinder	urn:care2repair:category:84
202	118	Digital scale	urn:care2repair:category:85
202	119	Electric baking tray	urn:care2repair:category:86
202	120	Electric knife	urn:care2repair:category:87
202	122	Food processor	urn:care2repair:category:89
202	123	Fryer	urn:care2repair:category:90
202	124	Griddle	urn:care2repair:category:91
202	125	Grill	urn:care2repair:category:92
202	126	Grinding mill	urn:care2repair:category:93
202	127	Hand mixer	urn:care2repair:category:94
202	128	Hot plate	urn:care2repair:category:95
202	129	Ice cream maker	urn:care2repair:category:96
202	130	Juice extractor / Juicer	urn:care2repair:category:97
202	131	Kitchen scale	urn:care2repair:category:98
202	132	Meat cutter	urn:care2repair:category:99
202	133	Milk frother	urn:care2repair:category:100
202	134	Pepper mill / Pepper grinder	urn:care2repair:category:101
202	135	Pizza oven	urn:care2repair:category:102
202	136	Popcorn machine	urn:care2repair:category:103
202	137	Pressure cooker	urn:care2repair:category:104
202	138	Raclette	urn:care2repair:category:105
202	139	Rice cooker	urn:care2repair:category:106
202	140	Rollator	urn:care2repair:category:107
202	141	Slicer	urn:care2repair:category:108
202	142	Slow cooker	urn:care2repair:category:109
202	143	Smoothie maker	urn:care2repair:category:110
202	144	Soup maker	urn:care2repair:category:111
202	145	Stand mixer	urn:care2repair:category:112
202	146	Steamer	urn:care2repair:category:113
202	147	Stick mixer (immersion blender)	urn:care2repair:category:114
202	148	Table grill	urn:care2repair:category:115
202	149	Toaster	urn:care2repair:category:116
202	150	Vacuum sealer	urn:care2repair:category:117
202	151	Waffle iron	urn:care2repair:category:118
202	152	Yogurt machine	urn:care2repair:category:119
203	153	Drip coffee maker	urn:care2repair:category:120
203	154	Egg cooker	urn:care2repair:category:121
203	155	Espresso machine	urn:care2repair:category:122
203	156	Kettle	urn:care2repair:category:123
203	157	Percolator	urn:care2repair:category:124
203	158	Pod/Capsule machine	urn:care2repair:category:125
102	50	Dishwasher	urn:care2repair:category:17
203	159	Teamaker / teasmade	urn:care2repair:category:126
204	160	Carpet cleaner	urn:care2repair:category:127
204	161	Handheld vacuum cleaner	urn:care2repair:category:128
204	162	Robotic vacuum cleaner	urn:care2repair:category:129
204	163	Upright vacuum cleaner	urn:care2repair:category:130
204	164	Vacuum cleaner	urn:care2repair:category:131
204	165	Water vacuum cleaner	urn:care2repair:category:132
205	166	Beard trimmer	urn:care2repair:category:133
205	167	Clipper / trimmer	urn:care2repair:category:134
205	168	Curler set	urn:care2repair:category:135
205	169	Curling iron	urn:care2repair:category:136
205	170	Electric hairbrush	urn:care2repair:category:137
205	171	Electric toothbrush	urn:care2repair:category:138
205	172	Epilator	urn:care2repair:category:139
205	173	Foot massage machine	urn:care2repair:category:140
205	174	Footbath	urn:care2repair:category:141
205	175	Hair clippers	urn:care2repair:category:142
205	176	Hair dryer	urn:care2repair:category:143
205	177	Hair straightener	urn:care2repair:category:144
205	178	Hair styler	urn:care2repair:category:145
205	179	Make-up mirror	urn:care2repair:category:146
205	180	Massage equipment	urn:care2repair:category:147
205	181	Nail care	urn:care2repair:category:148
205	182	Oral shower	urn:care2repair:category:149
205	183	Pedicure appliance	urn:care2repair:category:150
205	184	Shaver	urn:care2repair:category:151
205	185	Toothbrush	urn:care2repair:category:152
205	186	Water flosser	urn:care2repair:category:153
301	187	Computer power supply	urn:care2repair:category:154
301	188	Extension cord	urn:care2repair:category:155
301	189	External hard drive	urn:care2repair:category:156
301	190	Hard disk drive	urn:care2repair:category:157
301	191	Keyboard (computer)	urn:care2repair:category:158
301	192	Mouse	urn:care2repair:category:159
301	193	PC accessory	urn:care2repair:category:160
301	194	PC cable	urn:care2repair:category:161
301	195	Router	urn:care2repair:category:162
301	196	Switch	urn:care2repair:category:163
301	197	Touchpad / trackpad	urn:care2repair:category:164
302	198	Desktop computer	urn:care2repair:category:165
303	199	E-reader / E-book reader	urn:care2repair:category:166
303	200	Laptop	urn:care2repair:category:167
303	201	Tablet	urn:care2repair:category:6
304	202	Printer	urn:care2repair:category:168
304	203	Printer / Copier	urn:care2repair:category:169
103	51	Boiler	urn:care2repair:category:18
103	52	Hob (ceramic / induction/ solid plate)	urn:care2repair:category:19
103	53	Oven	urn:care2repair:category:20
103	54	Range (combined stovetop and oven)	urn:care2repair:category:21
103	55	Stovetop	urn:care2repair:category:22
104	56	Washing machine / Combi dryer	urn:care2repair:category:23
105	57	Centrifuge	urn:care2repair:category:24
105	58	Wash dryer (non-heat pump)	urn:care2repair:category:25
106	59	Heater	urn:care2repair:category:26
106	60	Ventilator	urn:care2repair:category:27
108	61	Fridge / combi freezer	urn:care2repair:category:28
109	62	Freezer	urn:care2repair:category:29
304	204	Printer / Copier / Scanner	urn:care2repair:category:170
304	205	Printer / Copier / Scanner / Fax	urn:care2repair:category:171
305	206	Telephone (not mobile or smartphone)	urn:care2repair:category:172
306	207	Smart Phone / Pager	urn:care2repair:category:173
306	208	Mobile phone / Cell phone	urn:care2repair:category:174
401	209	Calculator	urn:care2repair:category:175
401	210	Earbuds	urn:care2repair:category:176
401	211	Headphones	urn:care2repair:category:177
401	212	Headset	urn:care2repair:category:178
401	213	Hearing aid	urn:care2repair:category:179
401	214	MP3 player	urn:care2repair:category:180
401	215	Remote control	urn:care2repair:category:181
401	216	Voice recorder	urn:care2repair:category:182
402	217	Alarm clock  / radio	urn:care2repair:category:183
402	218	Car radio	urn:care2repair:category:184
402	219	DAB radio	urn:care2repair:category:185
402	220	Navigation system	urn:care2repair:category:186
402	221	Portable audio	urn:care2repair:category:187
402	222	Portable cassette player	urn:care2repair:category:188
402	223	Portable radio	urn:care2repair:category:189
402	224	Portable radio / CD player	urn:care2repair:category:190
402	225	Portable radio / Tape recorder	urn:care2repair:category:191
403	226	Amplifier	urn:care2repair:category:192
403	227	Blu Ray Player	urn:care2repair:category:193
403	228	Cassette player	urn:care2repair:category:194
403	229	CD player	urn:care2repair:category:195
403	230	Electric guitar	urn:care2repair:category:196
403	231	Electric piano	urn:care2repair:category:197
403	232	Guitar pedal	urn:care2repair:category:198
403	233	Karaokeset	urn:care2repair:category:199
403	234	Keyboard (musical instrument)	urn:care2repair:category:200
403	235	Microphone	urn:care2repair:category:201
403	236	Mini stereoset	urn:care2repair:category:202
403	237	Radio / Cassette player	urn:care2repair:category:203
403	238	Radio / CD player	urn:care2repair:category:204
403	239	Radio / CD player / Cassette player	urn:care2repair:category:205
403	240	Receiver	urn:care2repair:category:206
403	241	Sound mixer	urn:care2repair:category:207
403	242	Stereoset (hi-fi set)	urn:care2repair:category:208
403	243	Tape recorder	urn:care2repair:category:209
403	244	Tuner	urn:care2repair:category:210
403	245	Turntable	urn:care2repair:category:211
404	246	Beamer	urn:care2repair:category:212
404	247	Decoder TV	urn:care2repair:category:213
404	248	DVD Cinema System	urn:care2repair:category:214
404	249	DVD player / recorder	urn:care2repair:category:215
404	250	Film projector	urn:care2repair:category:216
404	251	Home cinema	urn:care2repair:category:217
404	252	Set-top box	urn:care2repair:category:218
404	253	Slide projector	urn:care2repair:category:219
404	254	Video tape player / recorder	urn:care2repair:category:220
405	255	Bluetooth speaker	urn:care2repair:category:221
405	256	Soundbar	urn:care2repair:category:222
405	257	Speaker	urn:care2repair:category:223
406	258	Digital compact camera	urn:care2repair:category:224
406	259	Photo camera	urn:care2repair:category:225
406	260	Video camera	urn:care2repair:category:226
407	261	Tube Television	urn:care2repair:category:227
408	262	Flat Display Panel Television (LCD, LED, Plasma)	urn:care2repair:category:228
501	263	Small lighting equipment (excl. LED & incandescent)	urn:care2repair:category:229
502	264	Compact Fluorescent Lamp (CFL)	urn:care2repair:category:230
503	265	Straight Tube Fluorescent Lamp (LFL, TL)	urn:care2repair:category:231
505	266	LED Lamp	urn:care2repair:category:232
506	267	Bicycle light	urn:care2repair:category:233
506	268	Ceiling lamp	urn:care2repair:category:234
506	269	Christmas decoration	urn:care2repair:category:235
506	270	Decorative or safety lights	urn:care2repair:category:236
506	271	Desk lamp	urn:care2repair:category:237
506	272	Fairy lights	urn:care2repair:category:238
506	273	Floor lamp	urn:care2repair:category:239
506	274	Magnifier with light	urn:care2repair:category:240
506	275	Night light	urn:care2repair:category:241
506	276	Outdoor lamp	urn:care2repair:category:242
506	277	Reading light	urn:care2repair:category:243
506	278	Solar lamp	urn:care2repair:category:244
506	279	Table lamp	urn:care2repair:category:245
506	280	Torch	urn:care2repair:category:246
601	281	Air compressor	urn:care2repair:category:247
601	282	Angle grinder / Disc cutter	urn:care2repair:category:248
601	283	Bag sewing machine	urn:care2repair:category:249
601	284	Barometer	urn:care2repair:category:250
601	285	Beer tap	urn:care2repair:category:251
601	286	Belt sander	urn:care2repair:category:252
601	287	Cable reel	urn:care2repair:category:253
601	288	Camera, analog	urn:care2repair:category:254
601	289	Chainsaw	urn:care2repair:category:255
601	290	Circular saw	urn:care2repair:category:256
601	291	Cut off saw	urn:care2repair:category:257
601	329	Strimmer	urn:care2repair:category:295
601	330	Tacker	urn:care2repair:category:296
601	331	Water blaster / High-pressure cleaner	urn:care2repair:category:297
601	332	Window washer	urn:care2repair:category:298
701	333	Drone	urn:care2repair:category:299
701	334	Electric train	urn:care2repair:category:300
701	335	Game	urn:care2repair:category:301
701	336	Hoverboard	urn:care2repair:category:302
701	337	Music box (toy)	urn:care2repair:category:303
701	338	Racing track	urn:care2repair:category:304
701	339	Remote controlled car	urn:care2repair:category:305
701	340	Robot	urn:care2repair:category:306
701	341	Singing doll	urn:care2repair:category:307
701	342	Teddy bear	urn:care2repair:category:308
701	343	Toy	urn:care2repair:category:309
701	344	Toy piano	urn:care2repair:category:310
702	345	Game console	urn:care2repair:category:311
702	346	Playstation	urn:care2repair:category:312
702	347	Wii	urn:care2repair:category:313
703	348	Electric bicycle	urn:care2repair:category:314
801	349	Blood pressure monitor	urn:care2repair:category:315
801	350	Thermometer	urn:care2repair:category:316
901	351	Smoke detector	urn:care2repair:category:317
601	292	Cutting machine	urn:care2repair:category:258
601	293	Dremel tool	urn:care2repair:category:259
601	294	Drilling machine	urn:care2repair:category:260
601	295	Drying hood	urn:care2repair:category:261
601	296	Edge cutter	urn:care2repair:category:262
601	297	Electric bed	urn:care2repair:category:263
601	298	Extractor hood	urn:care2repair:category:264
601	299	Fitness machine	urn:care2repair:category:265
601	300	Fridge	urn:care2repair:category:266
601	301	Glue gun	urn:care2repair:category:267
601	302	Gourmet set	urn:care2repair:category:268
601	303	Grinding machine	urn:care2repair:category:269
601	304	Hammer drill	urn:care2repair:category:270
601	305	Hand drill	urn:care2repair:category:271
601	306	Hedge shear / hedge trimmer	urn:care2repair:category:272
601	307	Jigsaw	urn:care2repair:category:273
601	308	Lawnmower	urn:care2repair:category:274
601	309	Leaf blower	urn:care2repair:category:275
601	310	Lighter	urn:care2repair:category:276
601	311	Milling cutter	urn:care2repair:category:277
601	312	Mobility scooter	urn:care2repair:category:278
601	313	Mop machine	urn:care2repair:category:279
601	314	Multitool	urn:care2repair:category:280
601	315	Nail milling machine	urn:care2repair:category:281
601	316	Oil filled radiator (mobile)	urn:care2repair:category:282
601	317	Overlock machine	urn:care2repair:category:283
601	318	Paint burner	urn:care2repair:category:284
601	319	Saber saw / reciprocating saw	urn:care2repair:category:285
601	320	Sander	urn:care2repair:category:286
601	321	Sawing machine	urn:care2repair:category:287
601	322	Scarifier	urn:care2repair:category:288
601	323	Screwdriver / Drilling machine	urn:care2repair:category:289
601	324	Sewing machine	urn:care2repair:category:290
601	325	Shredder	urn:care2repair:category:291
601	326	Soldering iron	urn:care2repair:category:292
601	327	Steam cleaner	urn:care2repair:category:293
601	328	Straight grinder	urn:care2repair:category:294
$data$, E'\r\n'), E'\r?\n') AS row_data
) AS rows;

-- Update the device type sequence

SELECT setval('device_type_id_seq', GREATEST(COALESCE(MAX(id), 0), 49), true)
FROM device_type;