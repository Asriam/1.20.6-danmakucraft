package com.adrian.thDanmakuCraft.world.lua;

import com.adrian.thDanmakuCraft.lua.LuaConstants;
import org.luaj.vm2.LuaValue;

public interface ILuaValue {

     static LuaValue setMeta(LuaValue luaValue){
        LuaValue meta = LuaValue.tableOf();
        meta.set("__index", luaValue);
        //LuaConstants.constantize(meta);
        return meta;
    }

    /*static LuaValue setConstantMeta(LuaValue luaValue){
        LuaValue meta = setMeta(luaValue);
        LuaConstants.constantize(meta);
        return meta;
    }*/

    static String getLuaClassName(LuaValue luaValue){
        if(luaValue.isstring()){
            return luaValue.checkjstring();
        }else if(luaValue.istable()){
            return luaValue.get(LuaKeys.CLASS_NAME).checkjstring();
        }
        return "";
    }

    default LuaValue ofLuaClass(){
        LuaValue library = LuaValue.tableOf();
        library.setmetatable(this.getMeta());
        return library;
    };

    LuaValue ofLuaValue();

    LuaValue getMeta();
}
