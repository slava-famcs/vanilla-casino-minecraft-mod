# Minecraft Java 26.3

Включите ZIP в меню наборов ресурсов. Выполняйте команды в мире с читами. Фасад смотрит на юг (+Z). Выберите один способ установки на точку, иначе поверхности совпадут.

## slot

Целиком, основание на уровне ног
~~~mcfunction
/summon minecraft:item_display ~0 ~0.5 ~0 {Tags:["vc_slot_whole"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:slot"}}}
~~~

Предметы
~~~mcfunction
/give @s minecraft:paper[minecraft:item_model="casino:slot"]
/give @s minecraft:paper[minecraft:item_model="casino:slot/body"]
/give @s minecraft:paper[minecraft:item_model="casino:slot/light"]
/give @s minecraft:paper[minecraft:item_model="casino:slot/mount"]
/give @s minecraft:paper[minecraft:item_model="casino:slot/lever"]
/give @s minecraft:paper[minecraft:item_model="casino:slot/reel_1"]
/give @s minecraft:paper[minecraft:item_model="casino:slot/reel_2"]
/give @s minecraft:paper[minecraft:item_model="casino:slot/reel_3"]
~~~

По частям, не двигайтесь между командами
~~~mcfunction
/summon minecraft:item_display ~0 ~0.5 ~0 {Tags:["vc_slot_body"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:slot/body"}}}
/summon minecraft:item_display ~0 ~1.65625 ~0.23125 {Tags:["vc_slot_light"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:slot/light"}}}
/summon minecraft:item_display ~0 ~0.5 ~0 {Tags:["vc_slot_mount"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:slot/mount"}}}
/summon minecraft:item_display ~0.625 ~1 ~-0.0625 {Tags:["vc_slot_lever"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:slot/lever"}}}
/summon minecraft:item_display ~-0.25 ~1.07812 ~-0.04375 {Tags:["vc_slot_reel_1"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:slot/reel_1"}}}
/summon minecraft:item_display ~0 ~1.07812 ~-0.04375 {Tags:["vc_slot_reel_2"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:slot/reel_2"}}}
/summon minecraft:item_display ~0.25 ~1.07812 ~-0.04375 {Tags:["vc_slot_reel_3"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:slot/reel_3"}}}
~~~

## roulette

Целиком, основание на уровне ног
~~~mcfunction
/summon minecraft:item_display ~0 ~0.5 ~0 {Tags:["vc_roulette_whole"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:roulette"}}}
~~~

Предметы
~~~mcfunction
/give @s minecraft:paper[minecraft:item_model="casino:roulette"]
/give @s minecraft:paper[minecraft:item_model="casino:roulette/body"]
/give @s minecraft:paper[minecraft:item_model="casino:roulette/rotor"]
/give @s minecraft:paper[minecraft:item_model="casino:roulette/beacon"]
~~~

По частям, не двигайтесь между командами
~~~mcfunction
/summon minecraft:item_display ~0 ~0.5 ~0 {Tags:["vc_roulette_body"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:roulette/body"}}}
/summon minecraft:item_display ~0 ~0.54375 ~0 {Tags:["vc_roulette_rotor"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:roulette/rotor"}}}
/summon minecraft:item_display ~0 ~0.5625 ~0 {Tags:["vc_roulette_beacon"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:roulette/beacon"}}}
~~~

## wheel

Целиком, основание на уровне ног
~~~mcfunction
/summon minecraft:item_display ~0 ~0.5 ~0 {Tags:["vc_wheel_whole"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:wheel"}}}
~~~

Предметы
~~~mcfunction
/give @s minecraft:paper[minecraft:item_model="casino:wheel"]
/give @s minecraft:paper[minecraft:item_model="casino:wheel/body"]
/give @s minecraft:paper[minecraft:item_model="casino:wheel/dial"]
/give @s minecraft:paper[minecraft:item_model="casino:wheel/pointer"]
~~~

По частям, не двигайтесь между командами
~~~mcfunction
/summon minecraft:item_display ~0 ~0.5 ~0 {Tags:["vc_wheel_body"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:wheel/body"}}}
/summon minecraft:item_display ~0 ~1 ~0.0625 {Tags:["vc_wheel_dial"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:wheel/dial"}}}
/summon minecraft:item_display ~0 ~1.5 ~0.15625 {Tags:["vc_wheel_pointer"],item_display:"none",item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"casino:wheel/pointer"}}}
~~~
