package com.itye.shorturl.mapper;

import com.itye.shorturl.entity.ShortLink;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ShortLinkMapper {

    int insert(ShortLink shortLink);

    ShortLink findByCode(@Param("code") String code);

    List<String> findAllCodes();

    int incrementVisitCount(@Param("code") String code);
}
