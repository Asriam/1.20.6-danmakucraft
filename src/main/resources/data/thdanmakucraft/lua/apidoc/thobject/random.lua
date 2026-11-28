---
--- RandomManager：容器層級的同步隨機數。
---
--- client / server 使用同一個 seed，每個 tick 會用 (seed, timer) 重新播種，
--- 所以只要在同一個 tick 內呼叫，兩邊拿到的隨機序列完全一致。
---
--- 取得方式：`self.container.random`（`THObjectContainer.random`）
---

---@class RandomManager
local RandomManager = {}

--- 回傳 0.0 ~ 1.0 的隨機浮點數。
---@return number
function RandomManager:nextFloat() end

--- 回傳 0.0 ~ 1.0 的隨機浮點數（double）。
---@return number
function RandomManager:nextDouble() end

--- 回傳常態分佈（高斯）隨機數。
---@return number
function RandomManager:nextGaussian() end

--- 回傳隨機布林值。
---@return boolean
function RandomManager:nextBoolean() end

--- 回傳 0 ~ bound-1 的隨機整數。
---@param bound number:integer 上限（不含）
---@return number:integer
function RandomManager:nextInt(bound) end

--- 回傳 [min, max) 的隨機整數。
---@param min number:integer
---@param max number:integer 上限（不含）
---@return number:integer
function RandomManager:intRange(min, max) end

--- 回傳 [min, max) 的隨機浮點數。
---@param min number
---@param max number
---@return number
function RandomManager:floatRange(min, max) end

--- 回傳 [min, max) 的隨機浮點數（double 版）。
---@param min number
---@param max number
---@return number
function RandomManager:doubleRange(min, max) end

--- 取得目前的隨機種子。
---@return number:integer
function RandomManager:getSeed() end

--- 設定隨機種子（想固定序列時使用）。
---@param seed number:integer
function RandomManager:setSeed(seed) end

return RandomManager