local num = 1

---@type Class|THBullet
local testBullet = core.defineClass()
function testBullet:onInit(i)
    self:setVelocity(math.vec3.new(0.2,0.0,0.0):yRot(Mth.PI*2/32*i),true)
    self:setNavi(true)
end

function testBullet:onTick()
    self:move(0.0,0.1,0.0)
end

---@type Class|THBullet
local testBullet2 = core.defineClass(testBullet)
---@param taskManager TaskManager
function testBullet2:onRegisterTasks(taskManager)
    ---@param target THBullet
    taskManager:registerTask("test", function(target, timer, lifetime)
        target:move(math.vec3.new(0.0,-0.1,0.0))
    end)
    --print("onRegisterTasks")
end

function testBullet2:onInit(i)
    self.class.super.onInit(self,i)
    --print("testBullet2")
    --self.taskManager:startTask("test",120,40)
end

function testBullet2:onTick()
    --self.class.super.onTick(self)
    if self.timer == 40 then
        self.taskManager:startTask("test",120)
    end
end

---@type Class|THCurvedLaser
local testLaser = core.defineClass()
function testLaser:onInit(i)
    self.autosave:register("params")
    self:setLifetime(600)
    self.params = {}
    self.params.angle = 360/num*i
    self:setWidth(0.01)
    self:growWidth(1,120)
    self:initPosition(math.vec3.of(self:getPosition()):add(math.vec3.new(0,10,0)))
    --self.taskManager:startTask("laser_width_set",120)
    --print(self:isClientSide())
end

function testLaser:onAddTasks()
end

function testLaser:onTick()
    local userRot = self.container.userRot
    local angle = self.params.angle
    self:setVelocityFromRotation(0.2,
            math.vec2.new(
                    0.0,
                    angle + 60 * Mth.sin(self.timer * 0.1) + userRot
            ),
            true,
            true);

    ---@type table<Entity>
    local players = self:getContainer():getPlayersInBound()
    if players ~= nil then
        for i, player in ipairs(players) do
            ---@type math.Vec3
            local pos = math.vec3.of(player:getPosition())
            self:setPosition(pos:add(math.vec3.new(0, -2 ,0)))
        end
    end
    

    for i=0,100 do
        local timer = self.timer
    end

    if self.timer == 40 then
        --self:growWidth(0.5,120)
    end
end

function testLaser:onRemove()
end


---@type Class|THObjectContainer
local container = core.defineSpellCardClass("testContainer")
function container:onConstruct()
    --self.autosave:register("sad")
    --self.autosave:register("userRot")
end

function container:onRegisterTasks(taskManager)
    self.taskManager:registerTask("test", function(target, timer)
        print("sad"..timer)
    end)
end

function container:onInit()
    local userRot = 0
    self.autosave:register("sad")
    self.autosave:register("userRot")
    self.userRot = userRot
    self:setMaxObjectAmount(100)
    for i = 1,num  do
        self:createTHCurvedLaser(testLaser, {i}, self:getPosition(),1,120,0.5)
    end

    for i = 1,60 do
        --self:createTHBullet(testBullet2, {i}, self:getPosition(),bullet_styles.ball_big,1)
    end
    self.sad = "sdfhhsdfubnsdfusbdufd"
end

function container:onTick()
    --print(self.sad)
    if(self:getTimer() == 2) then
        --self.taskManager:startTask("test")
    end
end

---@type Class|THBullet
local testBullet3 = core.defineClass()
function testBullet3:onInit()
    self:setLifetime(10000)
end

---@type Class|THObjectContainer
local container2 = core.defineSpellCardClass("testContainer2")
function container2:onInit()
    self:setSpellCardName("境符「波與粒的境界」")
    self:getMaxObjectAmount(10)
    self:setLifetime(300)
    self.taskManager:startTask("test",120)
    print("sad")
end

function container2:onTick()
    local timer = self:getTimer()

    ---@param _pos math.Vec3
    ---@param _angle math.Vec3
    local bbb = function(_pos,_angle)
        local bullet2 = self:createTHBullet(nil, {}, _pos,"grain_a",3)
        bullet2:setPosition(_pos:add(_angle:scale(2.0)))
        bullet2:setVelocity(_angle:scale(0.2),true)
        bullet2:setAccelerationFromDirection(0.02,_angle)
        bullet2:setLifetime(120)
        bullet2:setBlend("add")
    end

    if timer < 300 then
        local pos = self:getPosition()
        local rotation = math.vec3.new(0.0,0.0,1.0)
        local way = 6
        local rotate = math.vec2.new(
                Mth.DEG_TO_RAD*(math.pow(timer*0.1,2)+360/way),
                -Mth.DEG_TO_RAD*(math.pow(timer*0.08,2)+360/way))

        local angle = rotation:xRot(Mth.DEG_TO_RAD*90):xRot(rotate.x):yRot(rotate.y)
        bbb(pos,angle)

        local way2 = 4
        for i=1,(way2-1) do
            local angle2 = rotation:xRot(Mth.DEG_TO_RAD*90-Mth.DEG_TO_RAD*(180/way2)*i):yRot(Mth.DEG_TO_RAD*(180/way)*i)
            for j=0,(way) do
                local angle3 = angle2:yRot(-Mth.DEG_TO_RAD*(360/way)*j):normalize():xRot(rotate.x):yRot(rotate.y)
                bbb(pos,angle3)
            end
        end
        local angle3 = rotation:xRot(Mth.DEG_TO_RAD*90-Mth.DEG_TO_RAD*180):xRot(rotate.x):yRot(rotate.y)
        bbb(pos,angle3)
    end
end

---@type Class|THObjectContainer
local container3 = core.defineSpellCardClass("testContainer3")
function container3:onInit()
    --self:setSpellCardName("test")
    local _s = 0
    for key, style in pairs(core.bullet_styles) do
        for _i=1,16 do
            local bullet = self:createTHBullet(nil, {}, self:getPosition(), style, _i)
            bullet:setPosition(self:getPosition():add(math.vec3.new(_i*2,0,_s*2)))
            bullet:setLifetime(300)
            bullet:setBlend("add")
        end
        print(style)
        _s = _s + 1
    end
end

function container3:onTick()

end