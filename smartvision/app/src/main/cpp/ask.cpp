#include <atomic>
#include <vector>
#include <jni.h>
#include "mtmd-helper.h"
#include <memory>
#include <string>
#include <chrono>
#include <mutex>

using Clock = std::chrono::steady_clock;
static std::mutex serial;
static std::atomic<bool> stopped{false};
extern "C" JNIEXPORT void JNICALL Java_com_universalrp_smartvision_AskEngine_stop(JNIEnv*,jobject){stopped=true;}
static std::string str(JNIEnv *env,jstring value){
    const char *chars=env->GetStringUTFChars(value,nullptr);
    std::string result(chars);env->ReleaseStringUTFChars(value,chars);return result;
}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_universalrp_smartvision_AskEngine_run(JNIEnv *env,jobject,jstring directory,jstring question,jbyteArray rgb,jint w,jint h,jint mode){
    std::lock_guard<std::mutex> guard(serial);
    if(mode<0||mode>2)return nullptr; stopped=false;
    auto deadline=Clock::now()+std::chrono::seconds(15<<mode);
    auto abort=[](void* p){return stopped.load() || Clock::now()>=*static_cast<Clock::time_point*>(p);};
    if(w<1||h<1||w>512||h>512||env->GetArrayLength(rgb)!=w*h*3)return nullptr;
    try {
        static std::once_flag init;
        std::call_once(init,[]{llama_backend_init();});
        auto start=Clock::now();
        std::string dir=str(env,directory);
        auto mp=llama_model_default_params();mp.n_gpu_layers=0;
        std::unique_ptr<llama_model,decltype(&llama_model_free)> model(llama_model_load_from_file((dir+"/model.gguf").c_str(),mp),llama_model_free);
        if(!model)return nullptr;
        auto cp=llama_context_default_params();cp.n_ctx=2048;cp.n_batch=256;cp.n_threads=mode+2;cp.n_threads_batch=mode+2;cp.abort_callback=abort;cp.abort_callback_data=&deadline;
        std::unique_ptr<llama_context,decltype(&llama_free)> ctx(llama_init_from_model(model.get(),cp),llama_free);
        if(!ctx)return nullptr;
        auto vp=mtmd_context_params_default();vp.use_gpu=false;vp.n_threads=mode+2;
        std::unique_ptr<mtmd_context,decltype(&mtmd_free)> vision(mtmd_init_from_file((dir+"/vision.gguf").c_str(),model.get(),vp),mtmd_free);
        if(!vision)return nullptr;
        auto loaded=Clock::now();
        std::vector<unsigned char> pixels(w*h*3);
        env->GetByteArrayRegion(rgb,0,pixels.size(),reinterpret_cast<jbyte*>(pixels.data()));
        std::unique_ptr<mtmd_bitmap,decltype(&mtmd_bitmap_free)> bitmap(mtmd_bitmap_init(w,h,pixels.data()),mtmd_bitmap_free);
        const mtmd_bitmap *images[]={bitmap.get()};
        std::unique_ptr<mtmd_input_chunks,decltype(&mtmd_input_chunks_free)> chunks(mtmd_input_chunks_init(),mtmd_input_chunks_free);
        std::string prompt=std::string("<|im_start|>User:")+mtmd_default_marker()+str(env,question)+"<end_of_utterance>\nAssistant:";
        mtmd_input_text text{prompt.c_str(),true,true};
        if(!bitmap||!chunks||mtmd_tokenize(vision.get(),chunks.get(),&text,images,1))return nullptr;
        llama_pos pos=0;
        if(mtmd_helper_eval_chunks(vision.get(),ctx.get(),chunks.get(),0,0,256,true,&pos))return nullptr;
        std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> sampler(llama_sampler_init_greedy(),llama_sampler_free);
        auto vocab=llama_model_get_vocab(model.get());std::string answer;
        auto encoded=Clock::now();
        for(int i=0;i<(mode==0?16:mode==1?24:48)&&pos+i<2047;i++){
            if(abort(&deadline))return nullptr;
            auto token=llama_sampler_sample(sampler.get(),ctx.get(),-1);
            if(llama_vocab_is_eog(vocab,token))break;
            char piece[512];int n=llama_token_to_piece(vocab,token,piece,sizeof(piece),0,true);
            if(n<=0)break;
            answer.append(piece,n);
            if(answer.size()>12 && answer.back()=='.')break;
            for(size_t len=3;len<=40 && 3*len<=answer.size();++len){
                size_t end=answer.size();
                if(!answer.compare(end-len,len,answer,end-2*len,len) && !answer.compare(end-len,len,answer,end-3*len,len)){answer.resize(end-2*len);i=40;break;}
            }
            if(answer.find("<end_of_utterance>")!=std::string::npos)break;
            if(llama_decode(ctx.get(),llama_batch_get_one(&token,1)))break;
        }
        auto ms=[](auto d){return std::chrono::duration_cast<std::chrono::milliseconds>(d).count();};
        auto out=std::to_string(ms(loaded-start))+"/"+std::to_string(ms(Clock::now()-loaded))+"|"+std::to_string(ms(encoded-loaded))+"/"+std::to_string(ms(Clock::now()-encoded))+"\n"+answer;
        auto result=env->NewByteArray(out.size());if(result)env->SetByteArrayRegion(result,0,out.size(),reinterpret_cast<const jbyte*>(out.data()));return result;
    }catch(...){return nullptr;}
}
